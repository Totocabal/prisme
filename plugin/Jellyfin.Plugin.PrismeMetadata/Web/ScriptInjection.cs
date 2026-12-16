using System.Text;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Http;

namespace Jellyfin.Plugin.PrismeMetadata.Web;

/// <summary>Place le middleware d'injection en tête du traitement des requêtes.</summary>
public class PrismeStartupFilter : IStartupFilter
{
    public Action<IApplicationBuilder> Configure(Action<IApplicationBuilder> next) => app =>
    {
        app.UseMiddleware<IndexInjectionMiddleware>();
        next(app);
    };
}

/// <summary>
/// Ajoute une balise &lt;script&gt; à la page d'accueil de l'interface web pour charger le bouton Prisme.
/// Le fichier index.html du serveur n'est pas modifié sur le disque : l'ajout se fait à la volée.
/// </summary>
public class IndexInjectionMiddleware(RequestDelegate next)
{
    private const string Tag = "<script src=\"../Prisme/client.js\" defer></script>";

    public async Task InvokeAsync(HttpContext context)
    {
        var path = context.Request.Path.Value ?? string.Empty;
        var isIndex = HttpMethods.IsGet(context.Request.Method) &&
                      (path.EndsWith("/web/", StringComparison.OrdinalIgnoreCase) ||
                       path.EndsWith("/web/index.html", StringComparison.OrdinalIgnoreCase));
        if (!isIndex)
        {
            await next(context).ConfigureAwait(false);
            return;
        }

        // Réponse non compressée et complète, pour pouvoir y insérer la balise.
        context.Request.Headers.Remove("Accept-Encoding");
        context.Request.Headers.Remove("If-None-Match");
        context.Request.Headers.Remove("If-Modified-Since");

        var original = context.Response.Body;
        using var buffer = new MemoryStream();
        context.Response.Body = buffer;
        try
        {
            await next(context).ConfigureAwait(false);
        }
        finally
        {
            context.Response.Body = original;
        }

        buffer.Position = 0;
        var isHtml = context.Response.StatusCode == StatusCodes.Status200OK &&
                     (context.Response.ContentType ?? string.Empty).Contains("text/html", StringComparison.OrdinalIgnoreCase);
        if (!isHtml)
        {
            await buffer.CopyToAsync(original).ConfigureAwait(false);
            return;
        }

        var html = Encoding.UTF8.GetString(buffer.ToArray());
        if (!html.Contains("Prisme/client.js", StringComparison.Ordinal))
        {
            var index = html.LastIndexOf("</body>", StringComparison.OrdinalIgnoreCase);
            html = index >= 0 ? html.Insert(index, Tag) : html + Tag;
        }

        var bytes = Encoding.UTF8.GetBytes(html);
        context.Response.Headers.Remove("ETag");
        context.Response.ContentLength = bytes.Length;
        await original.WriteAsync(bytes).ConfigureAwait(false);
    }
}
