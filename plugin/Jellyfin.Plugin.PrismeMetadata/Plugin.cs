using System.Globalization;
using Jellyfin.Plugin.PrismeMetadata.Configuration;
using MediaBrowser.Common.Configuration;
using MediaBrowser.Common.Plugins;
using MediaBrowser.Model.Plugins;
using MediaBrowser.Model.Serialization;

namespace Jellyfin.Plugin.PrismeMetadata;

/// <summary>Plugin « Prisme Métadonnées » : complète les fiches en français.</summary>
public class Plugin : BasePlugin<PluginConfiguration>, IHasWebPages
{
    public Plugin(IApplicationPaths applicationPaths, IXmlSerializer xmlSerializer)
        : base(applicationPaths, xmlSerializer)
    {
        Instance = this;
    }

    public override string Name => "Prisme Métadonnées";

    public override string Description =>
        "Complète résumés, tags, classification, titre français, slogan et notes avec TMDb, OMDb, Wikipédia et Gemini.";

    public override Guid Id => Guid.Parse("5b0e7a1c-3f4d-4c8e-9a61-2d7f0b8c4e19");

    public static Plugin? Instance { get; private set; }

    public IEnumerable<PluginPageInfo> GetPages()
    {
        return
        [
            new PluginPageInfo
            {
                Name = Name,
                EmbeddedResourcePath = string.Format(CultureInfo.InvariantCulture, "{0}.Configuration.configPage.html", GetType().Namespace),
            },
        ];
    }
}
