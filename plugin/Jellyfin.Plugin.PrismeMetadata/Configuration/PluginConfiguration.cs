using MediaBrowser.Model.Plugins;

namespace Jellyfin.Plugin.PrismeMetadata.Configuration;

/// <summary>Réglages du plugin, modifiables dans Tableau de bord &gt; Extensions &gt; Prisme Métadonnées.</summary>
public class PluginConfiguration : BasePluginConfiguration
{
    // ---- Clés API (stockées uniquement sur le serveur) ----
    public string GeminiApiKey { get; set; } = string.Empty;

    public string GeminiModel { get; set; } = "gemini-flash-lite-latest";

    public string TmdbApiKey { get; set; } = string.Empty;

    public string OmdbApiKey { get; set; } = string.Empty;

    // ---- Recommandations ----

    /// <summary>Proposer « Pour toi » et « Dans le même esprit » aux applis (il faut aussi une clé Gemini).</summary>
    public bool EnableRecommendations { get; set; } = true;

    // ---- Catégories des applis ----

    /// <summary>Menu des applis, dans l'ordre ; null tant que l'administrateur n'a rien enregistré (catégories de départ).</summary>
    public List<Categories.CategoryDefinition>? Categories { get; set; }

    // ---- Langue cible ----
    public string Language { get; set; } = "fr";

    public string Country { get; set; } = "FR";

    /// <summary>Traduire aussi ce qui existe déjà en anglais (résumés, genres, tags, titres d'épisodes), pas seulement les champs vides.</summary>
    public bool TranslateExisting { get; set; } = true;

    // ---- Champs à compléter ----
    public bool FillOverview { get; set; } = true;

    public bool FillTags { get; set; } = true;

    public int MaxNewTags { get; set; } = 5;

    public bool FillGenres { get; set; } = true;

    public bool FillOfficialRating { get; set; } = true;

    public bool FillLocalizedTitle { get; set; } = true;

    public bool FillTagline { get; set; } = true;

    public bool UseImdbRating { get; set; } = true;

    public bool UseRottenTomatoes { get; set; } = true;

    // ---- Identification ----

    /// <summary>Retrouver le film ou la série d'après le nom du fichier et la durée ; dans le doute, garder des propositions.</summary>
    public bool AutoIdentify { get; set; } = true;

    // ---- Épisodes ----

    /// <summary>Retrouver numéro, titre et résumé des épisodes mal identifiés.</summary>
    public bool FixEpisodes { get; set; } = true;

    /// <summary>Reconnaître l'épisode par le titre présent dans le nom du fichier.</summary>
    public bool MatchEpisodeByTitle { get; set; } = true;

    /// <summary>En dernier recours, reconnaître l'épisode par sa durée (si une seule correspond dans la saison).</summary>
    public bool MatchEpisodeByRuntime { get; set; } = true;

        // ---- Fonctionnement ----

    /// <summary>Compléter automatiquement chaque nouvel élément lors de l'actualisation des métadonnées.</summary>
    public bool RunDuringRefresh { get; set; } = true;

    /// <summary>« Actualiser les métadonnées » sur un film ou une série relance le plugin, même si l'élément est déjà complété.</summary>
    public bool RefreshOnManualUpdate { get; set; } = true;

    /// <summary>Utiliser Wikipédia (fr) comme source complémentaire.</summary>
    public bool UseWikipedia { get; set; } = true;

    /// <summary>Pause entre deux éléments pendant la tâche planifiée (ménage les quotas des API).</summary>
    public int DelayBetweenItemsMs { get; set; } = 1500;
}
