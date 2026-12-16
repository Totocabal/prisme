using System.Globalization;
using System.Text;

namespace Jellyfin.Plugin.PrismeMetadata.Categories;

/// <summary>
/// Entrée de menu des applis Prisme (barre latérale TV et Web, rubriques du Mobile) : un nom, un picto,
/// des médiathèques et les supports où elle apparaît. L'ordre de la liste est l'ordre d'affichage.
/// </summary>
public class CategoryDefinition
{
    public string Id { get; set; } = string.Empty;

    public string Name { get; set; } = string.Empty;

    /// <summary>Nom d'un picto Prisme (« films », « shows », « youth »…) ; les applis remplacent un nom inconnu par « folder ».</summary>
    public string Icon { get; set; } = "folder";

    /// <summary>Ce que la catégorie montre de ses médiathèques : Movies, Shows ou Both.</summary>
    public string Content { get; set; } = CategoryContent.Movies;

    public List<string> LibraryIds { get; set; } = [];

    public bool ShowOnTv { get; set; } = true;

    public bool ShowOnMobile { get; set; } = true;

    public bool ShowOnWeb { get; set; } = true;
}

public static class CategoryContent
{
    public const string Movies = "Movies";
    public const string Shows = "Shows";
    public const string Both = "Both";

    public static readonly string[] All = [Movies, Shows, Both];
}

/// <summary>Médiathèque telle que la voient les règles par défaut.</summary>
public sealed record LibraryInfo(string Id, string Name, string? CollectionType);

/// <summary>
/// Catégories de départ, avec les mêmes règles que les applis avant les catégories : Films, Séries, Jeunesse.
/// Servies tant que l'administrateur n'a rien enregistré, pour suivre les médiathèques ajoutées entre-temps.
/// </summary>
public static class DefaultCategories
{
    private static readonly HashSet<string> SeriesNames = ["serie", "series", "series tv", "tv shows", "tvshows"];
    private static readonly HashSet<string> YouthNames = ["jeunesse", "enfants", "kids", "children"];

    public static List<CategoryDefinition> For(IReadOnlyList<LibraryInfo> libraries)
    {
        var youth = libraries.Where(l => YouthNames.Contains(Normalize(l.Name))).Select(l => l.Id).ToHashSet();
        var others = libraries.Where(l => !youth.Contains(l.Id)).ToList();
        return
        [
            new CategoryDefinition
            {
                Id = "Movies", Name = "Films", Icon = "films", Content = CategoryContent.Movies,
                LibraryIds = others.Where(l => !IsNamedSeries(l) && IsVideoType(l.CollectionType, "movies")).Select(l => l.Id).ToList(),
            },
            new CategoryDefinition
            {
                Id = "Shows", Name = "Séries", Icon = "shows", Content = CategoryContent.Shows,
                LibraryIds = others.Where(l => IsNamedSeries(l) || IsVideoType(l.CollectionType, "tvshows")).Select(l => l.Id).ToList(),
            },
            new CategoryDefinition
            {
                Id = "Youth", Name = "Jeunesse", Icon = "youth", Content = CategoryContent.Both,
                LibraryIds = libraries.Where(l => youth.Contains(l.Id)).Select(l => l.Id).ToList(),
            },
        ];
    }

    /// <summary>Remet une liste reçue d'un navigateur en état : noms, contenus et identifiants valides, sans doublon.</summary>
    public static List<CategoryDefinition> Sanitize(IEnumerable<CategoryDefinition> input)
    {
        var seen = new HashSet<string>(StringComparer.Ordinal);
        var result = new List<CategoryDefinition>();
        foreach (var c in input)
        {
            var name = (c.Name ?? string.Empty).Trim();
            if (name.Length == 0) continue;
            var id = string.IsNullOrWhiteSpace(c.Id) ? Guid.NewGuid().ToString("N") : c.Id.Trim();
            if (!seen.Add(id)) id = Guid.NewGuid().ToString("N");
            result.Add(new CategoryDefinition
            {
                Id = id,
                Name = name.Length > 40 ? name[..40] : name,
                Icon = string.IsNullOrWhiteSpace(c.Icon) ? "folder" : c.Icon.Trim(),
                Content = CategoryContent.All.Contains(c.Content) ? c.Content : CategoryContent.Movies,
                LibraryIds = (c.LibraryIds ?? []).Where(x => !string.IsNullOrWhiteSpace(x)).Select(NormalizeId).Distinct().ToList(),
                ShowOnTv = c.ShowOnTv,
                ShowOnMobile = c.ShowOnMobile,
                ShowOnWeb = c.ShowOnWeb,
            });
        }

        return result;
    }

    /// <summary>Même forme que les identifiants de /UserViews : 32 caractères hexadécimaux, sans tiret.</summary>
    public static string NormalizeId(string id) => id.Trim().Replace("-", string.Empty, StringComparison.Ordinal).ToLowerInvariant();

    private static bool IsNamedSeries(LibraryInfo l) =>
        SeriesNames.Contains(Normalize(l.Name)) &&
        l.CollectionType is null or "" or "tvshows" or "movies" or "mixed" or "homevideos";

    private static bool IsVideoType(string? type, string own) => type is null or "" or "mixed" || type == own;

    private static string Normalize(string name)
    {
        var decomposed = name.Trim().Normalize(NormalizationForm.FormD);
        var sb = new StringBuilder(decomposed.Length);
        foreach (var ch in decomposed)
        {
            if (CharUnicodeInfo.GetUnicodeCategory(ch) != UnicodeCategory.NonSpacingMark) sb.Append(ch);
        }

        return sb.ToString().ToLowerInvariant();
    }
}
