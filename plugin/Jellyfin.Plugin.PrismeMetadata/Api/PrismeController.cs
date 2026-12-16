using System.Reflection;
using MediaBrowser.Common.Api;
using MediaBrowser.Controller.Entities.Movies;
using MediaBrowser.Controller.Entities.TV;
using MediaBrowser.Controller.Library;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;

namespace Jellyfin.Plugin.PrismeMetadata.Api;

/// <summary>Points d'accès du plugin : traitement d'un seul élément et script du bouton de l'interface web.</summary>
[ApiController]
[Route("Prisme")]
public class PrismeController(ILibraryManager libraryManager, MetadataEnricher enricher, EpisodeFixer fixer) : ControllerBase
{
    /// <summary>« Rechercher les métadonnées avec Prisme » sur un seul film, une série (sans ses épisodes) ou un épisode.</summary>
    [HttpPost("Items/{itemId}/Enrich")]
    [Authorize(Policy = Policies.RequiresElevation)]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult> Enrich([FromRoute] Guid itemId, CancellationToken cancellationToken)
    {
        var item = libraryManager.GetItemById(itemId);
        if (item is null)
        {
            return NotFound();
        }

        if (item.IsLocked)
        {
            return Ok(new { changed = false, name = item.Name, message = "Élément verrouillé : rien n'a été modifié." });
        }

        bool changed;
        switch (item)
        {
            case Episode episode:
                changed = await fixer.FixAsync(episode, force: true, cancellationToken).ConfigureAwait(false);
                break;
            case Movie or Series:
                changed = await enricher.EnrichAsync(item, force: true, cancellationToken).ConfigureAwait(false);
                break;
            default:
                return Ok(new { changed = false, name = item.Name, message = "Prisme ne traite que les films, séries et épisodes." });
        }

        if (changed)
        {
            await item.UpdateToRepositoryAsync(ItemUpdateType.MetadataEdit, cancellationToken).ConfigureAwait(false);
        }

        return Ok(new { changed, name = item.Name, message = changed ? "Métadonnées mises à jour." : "Rien à compléter." });
    }

    /// <summary>Script ajouté à l'interface web : bouton Prisme sur la fiche d'un élément.</summary>
    [HttpGet("client.js")]
    [AllowAnonymous]
    public ActionResult ClientScript()
    {
        var assembly = Assembly.GetExecutingAssembly();
        var name = assembly.GetManifestResourceNames().First(n => n.EndsWith("prisme-client.js", StringComparison.Ordinal));
        using var stream = assembly.GetManifestResourceStream(name)!;
        using var reader = new StreamReader(stream);
        return Content(reader.ReadToEnd(), "application/javascript; charset=utf-8");
    }
}
