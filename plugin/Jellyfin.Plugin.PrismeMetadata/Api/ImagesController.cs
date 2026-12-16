using System.ComponentModel.DataAnnotations;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using MediaBrowser.Common.Api;
using MediaBrowser.Model.Entities;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;

namespace Jellyfin.Plugin.PrismeMetadata.Api;

public sealed record ImageSearchStatus(bool Available);

public sealed record ImageTitleList(IReadOnlyList<ImageTitle> Items);

public sealed record FoundImageList(IReadOnlyList<FoundImage> Images, int TotalRecordCount);

/// <summary>Recherche d'images par titre dans l'éditeur d'images. Réservé à qui peut modifier les fiches.</summary>
[ApiController]
[Authorize(Policy = Policies.RequiresElevation)]
[Route("Prisme/Images")]
public class ImagesController(TmdbImageClient tmdb) : ControllerBase
{
    private static Configuration.PluginConfiguration Config => Plugin.Instance!.Configuration;

    /// <summary>La recherche a besoin d'une clé TMDb ; elle n'est jamais envoyée au navigateur.</summary>
    [HttpGet]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<ImageSearchStatus> Status() => new ImageSearchStatus(!string.IsNullOrWhiteSpace(Config.TmdbApiKey));

    [HttpGet("Titles")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public async Task<ActionResult<ImageTitleList>> Titles([FromQuery, Required, MaxLength(200)] string query, [FromQuery] string? preferredKind, CancellationToken ct) =>
        new ImageTitleList(string.IsNullOrWhiteSpace(query) || string.IsNullOrWhiteSpace(Config.TmdbApiKey)
            ? []
            : await tmdb.SearchAsync(query.Trim(), preferredKind, Config.TmdbApiKey, Config.Language, ct).ConfigureAwait(false));

    [HttpGet("Titles/{kind}/{id:int}")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<FoundImageList>> Images(
        [FromRoute] string kind, [FromRoute] int id, [FromQuery] ImageType type, [FromQuery] bool includeAllLanguages,
        [FromQuery] int startIndex, [FromQuery] int limit, CancellationToken ct)
    {
        if (!TmdbImageClient.Kinds.Contains(kind) || string.IsNullOrWhiteSpace(Config.TmdbApiKey))
        {
            return NotFound();
        }

        var images = await tmdb.GetImagesAsync(kind, id, type, includeAllLanguages, Config.TmdbApiKey, Config.Language, ct).ConfigureAwait(false);
        return new FoundImageList(images.Skip(Math.Max(0, startIndex)).Take(limit is > 0 and <= 100 ? limit : 30).ToList(), images.Count);
    }
}
