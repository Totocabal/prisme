using System.Text.Json;
using Microsoft.Extensions.Logging;

namespace Jellyfin.Plugin.PrismeMetadata.Recommendations;

/// <summary>Résultats gardés sur disque : un redémarrage du serveur ne relance pas les calculs.</summary>
internal sealed class RecommendationCache(string path, ILogger logger)
{
    private readonly Lock _lock = new();
    private Dictionary<string, Entry>? _entries;

    public IReadOnlyList<Pick>? Get(string key, string signature, TimeSpan lifetime)
    {
        lock (_lock)
        {
            return Entries().TryGetValue(key, out var entry) && entry.Signature == signature && DateTime.UtcNow - entry.Created < lifetime
                ? entry.Picks
                : null;
        }
    }

    public int Count
    {
        get
        {
            lock (_lock)
            {
                return Entries().Count(e => e.Value.Expires >= DateTime.UtcNow);
            }
        }
    }

    public void Clear()
    {
        lock (_lock)
        {
            _entries = [];
            try
            {
                File.Delete(path);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                logger.LogWarning("Prisme : cache des recommandations non supprimé ({Message})", e.Message);
            }
        }
    }

    public void Set(string key, string signature, IReadOnlyList<Pick> picks, TimeSpan lifetime)
    {
        lock (_lock)
        {
            var entries = Entries();
            foreach (var old in entries.Where(e => e.Value.Expires < DateTime.UtcNow).Select(e => e.Key).ToList())
            {
                entries.Remove(old);
            }

            entries[key] = new Entry(signature, DateTime.UtcNow, DateTime.UtcNow + lifetime, picks);
            try
            {
                Directory.CreateDirectory(Path.GetDirectoryName(path)!);
                var temporary = path + ".tmp";
                File.WriteAllText(temporary, JsonSerializer.Serialize(entries));
                File.Move(temporary, path, overwrite: true);
            }
            catch (Exception e) when (e is IOException or UnauthorizedAccessException)
            {
                logger.LogWarning("Prisme : cache des recommandations non enregistré ({Message})", e.Message);
            }
        }
    }

    private Dictionary<string, Entry> Entries()
    {
        if (_entries is not null)
        {
            return _entries;
        }

        try
        {
            _entries = File.Exists(path) ? JsonSerializer.Deserialize<Dictionary<string, Entry>>(File.ReadAllText(path)) : null;
        }
        catch (Exception e) when (e is IOException or UnauthorizedAccessException or JsonException)
        {
            logger.LogWarning("Prisme : cache des recommandations illisible ({Message})", e.Message);
        }

        return _entries ??= [];
    }

    private sealed record Entry(string Signature, DateTime Created, DateTime Expires, IReadOnlyList<Pick> Picks);
}
