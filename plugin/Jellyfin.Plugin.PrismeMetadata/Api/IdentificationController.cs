using Jellyfin.Plugin.PrismeMetadata.Identification;
using MediaBrowser.Common.Api;
using MediaBrowser.Controller.Library;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;

namespace Jellyfin.Plugin.PrismeMetadata.Api;

public sealed record IdentificationStatus(bool Available, bool Enabled, IReadOnlyList<DoubtfulTitle> Items);

/// <summary>Numéro TMDb choisi parmi les propositions, ou saisi à la main.</summary>
public sealed record IdentificationChoice(int TmdbId);

/// <summary>Titres à départager (Administration &gt; Prisme &gt; Identification). Réservé aux administrateurs.</summary>
[ApiController]
[Authorize(Policy = Policies.RequiresElevation)]
[Route("Prisme/Admin/Identification")]
public class IdentificationController(TitleIdentifier identifier, ILibraryManager library) : ControllerBase
{
    [HttpGet]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<IdentificationStatus> List() =>
        new IdentificationStatus(identifier.Available, Plugin.Instance?.Configuration.AutoIdentify == true, identifier.Doubtful);

    /// <summary>Pose le titre choisi ; Jellyfin reprend aussitôt la fiche et les images TMDb.</summary>
    [HttpPost("{itemId}/Apply")]
    [ProducesResponseType(StatusCodes.Status204NoContent)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult> Apply([FromRoute] Guid itemId, [FromBody] IdentificationChoice choice, CancellationToken ct)
    {
        if (library.GetItemById(itemId) is not { } item)
        {
            return NotFound();
        }

        var proposal = await identifier.FindProposalAsync(item, choice.TmdbId, ct).ConfigureAwait(false);
        if (proposal is null)
        {
            return NotFound();
        }

        await identifier.ApplyAsync(item, proposal, chosen: true, ct).ConfigureAwait(false);
        return NoContent();
    }

    /// <summary>Garde l'identification actuelle : le titre n'est plus signalé.</summary>
    [HttpPost("{itemId}/Dismiss")]
    [ProducesResponseType(StatusCodes.Status204NoContent)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult> Dismiss([FromRoute] Guid itemId, CancellationToken ct)
    {
        if (library.GetItemById(itemId) is not { } item)
        {
            return NotFound();
        }

        await identifier.DismissAsync(item, ct).ConfigureAwait(false);
        return NoContent();
    }

    /// <summary>Nouvelles propositions pour un titre, avec un autre nom à chercher si besoin.</summary>
    [HttpGet("{itemId}/Proposals")]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status404NotFound)]
    public async Task<ActionResult<IReadOnlyList<Proposal>>> Proposals([FromRoute] Guid itemId, [FromQuery] string? query, CancellationToken ct)
    {
        if (library.GetItemById(itemId) is not { } item)
        {
            return NotFound();
        }

        var kind = item is MediaBrowser.Controller.Entities.TV.Series ? "tv" : "movie";
        var proposals = await identifier.ProposeAsync(item, kind, item.Path, query, null, ct).ConfigureAwait(false);
        return proposals.Take(8).ToList();
    }
}
