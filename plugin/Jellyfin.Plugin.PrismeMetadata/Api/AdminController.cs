using System.Net.Http.Headers;
using Jellyfin.Plugin.PrismeMetadata.Recommendations;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Common.Api;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Api;

/// <summary>État d'une clé : jamais la clé elle-même.</summary>
public sealed record ServiceState(bool Configured);

public sealed record ServicesStatus(
    ServiceState Tmdb,
    ServiceState Omdb,
    ServiceState Gemini,
    string GeminiModel,
    bool RecommendationsEnabled,
    int CachedRecommendations);

/// <summary>Changements demandés : null laisse la valeur telle quelle, une chaîne vide retire la clé.</summary>
public sealed record ServicesUpdate(
    string? TmdbApiKey,
    string? OmdbApiKey,
    string? GeminiApiKey,
    string? GeminiModel,
    bool? RecommendationsEnabled);

/// <summary>Clé à essayer ; sans clé, on essaie celle qui est enregistrée.</summary>
public sealed record ServiceTest(string? ApiKey, string? Model);

public sealed record ServiceTestResult(bool Ok, string Message);

/// <summary>
/// Rubrique « Prisme » de l'administration. Les clés ne font que l'aller : le navigateur peut en enregistrer
/// ou en essayer une, mais ne reçoit jamais que leur état.
/// Comme les routes /Startup de Jellyfin : ouvert pendant l'assistant de premier démarrage (étape « Services
/// facultatifs »), réservé aux administrateurs une fois l'assistant terminé.
/// </summary>
[ApiController]
[Authorize(Policy = Policies.FirstTimeSetupOrElevated)]
[Route("Prisme/Admin")]
public class AdminController(
    RecommendationService recommendations,
    IHttpClientFactory factory,
    ILogger<AdminController> logger) : ControllerBase
{
    private static readonly string GeminiHost =
        Environment.GetEnvironmentVariable("PRISME_GEMINI_URL") ?? "https://generativelanguage.googleapis.com";

    private static Plugin Instance => Plugin.Instance!;

    [HttpGet("Services")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<ServicesStatus> Status()
    {
        var config = Instance.Configuration;
        return new ServicesStatus(
            new ServiceState(!string.IsNullOrWhiteSpace(config.TmdbApiKey)),
            new ServiceState(!string.IsNullOrWhiteSpace(config.OmdbApiKey)),
            new ServiceState(!string.IsNullOrWhiteSpace(config.GeminiApiKey)),
            config.GeminiModel,
            config.EnableRecommendations,
            recommendations.CachedCount);
    }

    [HttpPost("Services")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<ServicesStatus> Update([FromBody] ServicesUpdate update)
    {
        var config = Instance.Configuration;
        var geminiChanged = false;
        if (update.TmdbApiKey is not null)
        {
            config.TmdbApiKey = update.TmdbApiKey.Trim();
        }

        if (update.OmdbApiKey is not null)
        {
            config.OmdbApiKey = update.OmdbApiKey.Trim();
        }

        if (update.GeminiApiKey is not null)
        {
            geminiChanged = config.GeminiApiKey != update.GeminiApiKey.Trim();
            config.GeminiApiKey = update.GeminiApiKey.Trim();
        }

        if (!string.IsNullOrWhiteSpace(update.GeminiModel))
        {
            geminiChanged |= config.GeminiModel != update.GeminiModel.Trim();
            config.GeminiModel = update.GeminiModel.Trim();
        }

        if (update.RecommendationsEnabled is { } enabled)
        {
            config.EnableRecommendations = enabled;
        }

        Instance.SaveConfiguration();

        // Une autre clé ou un autre modèle : les anciens échecs ne doivent plus bloquer les demandes.
        if (geminiChanged)
        {
            recommendations.ClearCache();
        }

        return Status();
    }

    [HttpPost("Services/{service}/Test")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<ServiceTestResult>> Test([FromRoute] string service, [FromBody] ServiceTest? test, CancellationToken ct)
    {
        var config = Instance.Configuration;
        var typed = test?.ApiKey?.Trim();
        switch (service.ToLowerInvariant())
        {
            case "tmdb":
                return await Check(
                    string.IsNullOrEmpty(typed) ? config.TmdbApiKey : typed,
                    key => new HttpRequestMessage(
                        HttpMethod.Get, $"https://api.themoviedb.org/3/configuration?api_key={Uri.EscapeDataString(key)}"),
                    "TMDb",
                    ct).ConfigureAwait(false);
            case "omdb":
                return await Check(
                    string.IsNullOrEmpty(typed) ? config.OmdbApiKey : typed,
                    key => new HttpRequestMessage(
                        HttpMethod.Get, $"https://www.omdbapi.com/?i=tt0111161&apikey={Uri.EscapeDataString(key)}"),
                    "OMDb",
                    ct).ConfigureAwait(false);
            case "gemini":
                var model = string.IsNullOrWhiteSpace(test?.Model) ? config.GeminiModel : test.Model.Trim();
                return await Check(
                    string.IsNullOrEmpty(typed) ? config.GeminiApiKey : typed,
                    key =>
                    {
                        var request = new HttpRequestMessage(
                            HttpMethod.Get, $"{GeminiHost}/v1beta/models/{Uri.EscapeDataString(model)}");
                        request.Headers.TryAddWithoutValidation("x-goog-api-key", key);
                        return request;
                    },
                    $"Gemini ({model})",
                    ct).ConfigureAwait(false);
            default:
                return NotFound();
        }
    }

    [HttpDelete("Recommendations/Cache")]
    [ProducesResponseType(StatusCodes.Status204NoContent)]
    public ActionResult ClearRecommendations()
    {
        recommendations.ClearCache();
        return NoContent();
    }

    /// <summary>Un appel léger au service : la réponse dit seulement si la clé est acceptée.</summary>
    private async Task<ServiceTestResult> Check(string key, Func<string, HttpRequestMessage> build, string name, CancellationToken ct)
    {
        if (string.IsNullOrWhiteSpace(key))
        {
            return new ServiceTestResult(false, "Aucune clé à essayer.");
        }

        try
        {
            using var request = build(key);
            request.Headers.UserAgent.ParseAdd(Http.UserAgent);
            request.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/json"));
            using var timeout = CancellationTokenSource.CreateLinkedTokenSource(ct);
            timeout.CancelAfter(TimeSpan.FromSeconds(15));
            using var response = await factory.CreateClient().SendAsync(request, timeout.Token).ConfigureAwait(false);
            var body = await response.Content.ReadAsStringAsync(timeout.Token).ConfigureAwait(false);

            // OMDb répond 200 même quand la clé est refusée.
            var ok = response.IsSuccessStatusCode && !body.Contains("\"Response\":\"False\"", StringComparison.Ordinal);
            return ok
                ? new ServiceTestResult(true, $"{name} accepte la clé.")
                : new ServiceTestResult(false, (int)response.StatusCode switch
                {
                    400 or 401 or 403 => $"{name} refuse cette clé.",
                    404 => $"{name} ne connaît pas ce modèle.",
                    429 => $"{name} accepte la clé mais le quota est atteint pour l'instant.",
                    _ when response.IsSuccessStatusCode => $"{name} refuse cette clé.",
                    var status => $"{name} a répondu {status}.",
                });
        }
        catch (Exception e) when (e is HttpRequestException or TaskCanceledException && !ct.IsCancellationRequested)
        {
            logger.LogWarning("Prisme : {Service} injoignable pendant l'essai ({Message})", name, e.Message);
            return new ServiceTestResult(false, $"{name} est injoignable depuis le serveur.");
        }
    }
}
