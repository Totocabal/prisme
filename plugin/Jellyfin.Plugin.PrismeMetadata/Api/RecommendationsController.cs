using Jellyfin.Data.Enums;
using Jellyfin.Database.Implementations.Entities;
using Jellyfin.Plugin.PrismeMetadata.Recommendations;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Library;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;

namespace Jellyfin.Plugin.PrismeMetadata.Api;

public sealed record RecommendationStatus(bool Available);

public sealed record RecommendationList(IReadOnlyList<Pick> Items);

/// <summary>Recommandations pour les applis Prisme. Le compte vient toujours du jeton, jamais d'un paramètre.</summary>
[ApiController]
[Authorize]
[Route("Prisme/Recommendations")]
public class RecommendationsController(RecommendationService service, IUserManager userManager, ILibraryManager libraryManager) : ControllerBase
{
    /// <summary>Indique aux applis si une clé Gemini est réglée, sans jamais la donner.</summary>
    [HttpGet]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<RecommendationStatus> Status() => new RecommendationStatus(RecommendationService.Available);

    /// <summary>« Pour toi » : titres pas encore vus, choisis selon l'historique du compte.</summary>
    [HttpGet("ForYou")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    public async Task<ActionResult<RecommendationList>> ForYou([FromQuery] string libraryIds, [FromQuery] string types, CancellationToken ct)
    {
        if (CurrentUser() is not { } user)
        {
            return StatusCode(StatusCodes.Status403Forbidden);
        }

        var kinds = (types ?? string.Empty).Split(',').Select(t => t switch
        {
            "Movie" => BaseItemKind.Movie,
            "Series" => BaseItemKind.Series,
            _ => (BaseItemKind?)null,
        }).OfType<BaseItemKind>().Distinct().Order().ToArray();
        return kinds.Length == 0
            ? BadRequest()
            : new RecommendationList(await service.ForYouAsync(user, Ids(libraryIds), kinds, ct).ConfigureAwait(false));
    }

    /// <summary>« Dans le même esprit » que ce film, dans les bibliothèques indiquées (toutes par défaut).</summary>
    [HttpGet("Similar/{itemId}")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status403Forbidden)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<RecommendationList>> Similar([FromRoute] Guid itemId, [FromQuery] string? libraryIds, CancellationToken ct)
    {
        if (CurrentUser() is not { } user)
        {
            return StatusCode(StatusCodes.Status403Forbidden);
        }

        return libraryManager.GetItemById<Movie>(itemId, user) is { } movie
            ? new RecommendationList(await service.SimilarAsync(user, movie, Ids(libraryIds), ct).ConfigureAwait(false))
            : NotFound();
    }

    /// <summary>Une clé d'API du serveur n'a pas de compte : elle n'a donc pas de goûts.</summary>
    private User? CurrentUser() =>
        Guid.TryParse(User.FindFirst("Jellyfin-UserId")?.Value, out var id) && id != Guid.Empty ? userManager.GetUserById(id) : null;

    private static List<Guid> Ids(string? value) =>
        (value ?? string.Empty).Split(',', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries)
            .Select(v => Guid.TryParse(v, out var id) ? id : Guid.Empty).Where(id => id != Guid.Empty).Distinct().ToList();
}
