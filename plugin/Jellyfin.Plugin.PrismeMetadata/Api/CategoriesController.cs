using Jellyfin.Plugin.PrismeMetadata.Categories;
using MediaBrowser.Common.Api;
using MediaBrowser.Controller.Library;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;

namespace Jellyfin.Plugin.PrismeMetadata.Api;

/// <param name="IsDefault">Vrai tant que l'administrateur n'a rien enregistré : la liste suit alors les médiathèques.</param>
public sealed record CategoryList(bool IsDefault, IReadOnlyList<CategoryDefinition> Categories);

/// <summary>
/// Catégories des applis Prisme. Toute session connectée les lit (les applis en construisent leur menu) ;
/// seuls les administrateurs les modifient, depuis Administration &gt; Prisme &gt; Catégories.
/// </summary>
[ApiController]
[Authorize]
[Route("Prisme/Categories")]
public class CategoriesController(ILibraryManager libraryManager) : ControllerBase
{
    private static Plugin Instance => Plugin.Instance!;

    [HttpGet]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<CategoryList> Get()
    {
        var saved = Instance.Configuration.Categories;
        return saved is { Count: > 0 }
            ? new CategoryList(false, saved)
            : new CategoryList(true, DefaultCategories.For(Libraries()));
    }

    [HttpPost]
    [Authorize(Policy = Policies.RequiresElevation)]
    [ProducesResponseType(StatusCodes.Status200OK)]
    [ProducesResponseType(StatusCodes.Status400BadRequest)]
    public ActionResult<CategoryList> Save([FromBody] List<CategoryDefinition> categories)
    {
        var clean = DefaultCategories.Sanitize(categories ?? []);
        if (clean.Count == 0) return BadRequest("Il faut au moins une catégorie.");
        Instance.Configuration.Categories = clean;
        Instance.SaveConfiguration();
        return new CategoryList(false, clean);
    }

    /// <summary>Revient aux catégories de départ (Films, Séries, Jeunesse), qui suivent de nouveau les médiathèques.</summary>
    [HttpDelete]
    [Authorize(Policy = Policies.RequiresElevation)]
    [ProducesResponseType(StatusCodes.Status200OK)]
    public ActionResult<CategoryList> Reset()
    {
        Instance.Configuration.Categories = null;
        Instance.SaveConfiguration();
        return Get();
    }

    private List<LibraryInfo> Libraries() => libraryManager.GetVirtualFolders()
        .Select(f => new LibraryInfo(DefaultCategories.NormalizeId(f.ItemId), f.Name, f.CollectionType?.ToString().ToLowerInvariant()))
        .ToList();
}
