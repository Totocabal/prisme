using Jellyfin.Plugin.PrismeMetadata.Recommendations;
using Jellyfin.Plugin.PrismeMetadata.Sources;
using Jellyfin.Plugin.PrismeMetadata.Web;
using Microsoft.AspNetCore.Hosting;
using MediaBrowser.Controller;
using MediaBrowser.Controller.Plugins;
using Microsoft.Extensions.DependencyInjection;

namespace Jellyfin.Plugin.PrismeMetadata;

/// <summary>Déclare les services du plugin auprès de Jellyfin.</summary>
public class PluginServiceRegistrator : IPluginServiceRegistrator
{
    public void RegisterServices(IServiceCollection serviceCollection, IServerApplicationHost applicationHost)
    {
        serviceCollection.AddSingleton<TmdbClient>();
        serviceCollection.AddSingleton<TmdbImageClient>();
        serviceCollection.AddSingleton<TmdbTvClient>();
        serviceCollection.AddSingleton<TmdbMatchClient>();
        serviceCollection.AddSingleton<Identification.TitleIdentifier>();
        serviceCollection.AddHostedService<Identification.IdentificationWatcher>();
        serviceCollection.AddSingleton<Providers.TmdbSeriesFiller>();
        serviceCollection.AddHostedService<Providers.TmdbSeriesImageWatcher>();
        serviceCollection.AddSingleton<OmdbClient>();
        serviceCollection.AddSingleton<WikipediaClient>();
        serviceCollection.AddSingleton<GeminiClient>();
        serviceCollection.AddSingleton<MetadataEnricher>();
        serviceCollection.AddSingleton<EpisodeFixer>();
        serviceCollection.AddSingleton<RecommendationService>();

        // Bouton « Rechercher les métadonnées avec Prisme » sur la fiche des éléments (interface web).
        serviceCollection.AddTransient<IStartupFilter, PrismeStartupFilter>();
    }
}
