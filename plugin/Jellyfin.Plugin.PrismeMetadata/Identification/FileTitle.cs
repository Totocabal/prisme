using System.Globalization;
using System.Text;
using System.Text.RegularExpressions;

namespace Jellyfin.Plugin.PrismeMetadata.Identification;

/// <summary>Titres à chercher et année, tirés du nom d'un fichier ou d'un dossier.</summary>
public sealed record FileGuess(IReadOnlyList<string> Queries, int? Year);

/// <summary>
/// Lit un nom de fichier comme « Le.Diner.de.Cons.1998.FRENCH.1080p.BluRay.x264-GRP.mkv » :
/// le titre s'arrête à l'année ou au premier mot technique (qualité, langue, encodage…).
/// </summary>
public static partial class FileTitle
{
    /// <summary>Mots qui ne font jamais partie d'un titre dans un nom de fichier.</summary>
    private static readonly HashSet<string> Junk = new(StringComparer.OrdinalIgnoreCase)
    {
        "480p", "576p", "720p", "1080p", "1080i", "2160p", "4320p", "4k", "8k", "uhd", "hdr", "hdr10", "hdr10+", "dv", "dovi",
        "bluray", "blu-ray", "bdrip", "brrip", "bdremux", "dvdrip", "dvd", "dvdscr", "dvd5", "dvd9", "webrip", "web-dl", "webdl",
        "web", "hdtv", "hdrip", "tvrip", "hdlight", "mhd", "remux", "x264", "x265", "h264", "h265", "h.264", "h.265", "hevc",
        "avc", "xvid", "divx", "av1", "vp9", "aac", "ac3", "eac3", "dts", "dts-hd", "truehd", "atmos", "ddp", "ddp5", "dd5",
        "flac", "mp3", "10bit", "8bit", "french", "truefrench", "vff", "vfq", "vf", "vf2", "vfi", "vo", "vost", "vostfr",
        "multi", "multi-vf", "subfrench", "stfr", "english", "eng", "fr", "proper", "repack", "extended", "unrated",
        "remastered", "imax", "internal", "limited", "complete", "integrale", "intégrale", "hybrid", "nf", "amzn", "dsnp",
        "hmax", "atvp", "custom", "saison", "season", "mkv", "mp4", "avi", "m2ts",
    };

    public static FileGuess Guess(string? path, bool isFolder, string? fallbackName)
    {
        var queries = new List<string>();
        int? year = null;

        void Add(string? raw)
        {
            if (string.IsNullOrWhiteSpace(raw))
            {
                return;
            }

            var (title, found) = Clean(raw);
            year ??= found;
            if (title.Length > 0 && !queries.Contains(title, StringComparer.OrdinalIgnoreCase))
            {
                queries.Add(title);
            }
        }

        if (!string.IsNullOrWhiteSpace(path))
        {
            var trimmed = path.TrimEnd('/', '\\');
            if (isFolder)
            {
                Add(Path.GetFileName(trimmed));
            }
            else
            {
                var file = Path.GetFileNameWithoutExtension(trimmed);
                var folder = Path.GetFileName(Path.GetDirectoryName(trimmed));
                if (!Generic(file))
                {
                    Add(file);
                }

                // Le dossier ne sert que s'il nomme visiblement le film (« Dune (2021) ») ou si le fichier ne dit rien :
                // sinon ce serait souvent la médiathèque elle-même (« Films »).
                if (folder is not null && (Generic(file) || Clean(folder).Year is not null))
                {
                    Add(folder);
                }
            }
        }

        Add(fallbackName);

        // « Alien - Le Huitième Passager » : TMDb connaît parfois seulement la première partie.
        foreach (var query in queries.ToList())
        {
            var dash = query.IndexOf(" - ", StringComparison.Ordinal);
            if (dash > 1)
            {
                var head = query[..dash].Trim();
                if (!queries.Contains(head, StringComparer.OrdinalIgnoreCase))
                {
                    queries.Add(head);
                }
            }
        }

        return new FileGuess(queries.Take(4).ToList(), year);
    }

    /// <summary>Titre lisible et année d'un nom brut.</summary>
    public static (string Title, int? Year) Clean(string raw)
    {
        var text = Brackets().Replace(raw, " ");
        text = text.Replace('_', ' ');
        // Points et tirets bas séparent les mots ; un sigle à points (« S.W.A.T. ») devient « SWAT ».
        text = Acronym().Replace(text, m => m.Value.Replace(".", string.Empty, StringComparison.Ordinal) + " ");
        text = text.Replace('.', ' ');
        text = Spaces().Replace(text, " ").Trim();

        int? year = null;
        foreach (Match match in Years().Matches(text))
        {
            var before = text[..match.Index].Trim(' ', '(', '[', '-', ',');
            // « 1917 » ou « 2001 l'odyssée » : une année en tête est le titre, pas la date de sortie.
            if (before.Length == 0)
            {
                continue;
            }

            year = int.Parse(match.Value, CultureInfo.InvariantCulture);
            text = before;
            break;
        }

        var words = new List<string>();
        foreach (var word in text.Split(' ', StringSplitOptions.RemoveEmptyEntries))
        {
            var bare = word.Trim('(', ')', '[', ']', ',', ';');
            if (Junk.Contains(bare) || Episode().IsMatch(bare) || Resolution().IsMatch(bare))
            {
                break;
            }

            words.Add(word);
        }

        var title = string.Join(' ', words).Replace("(", string.Empty, StringComparison.Ordinal).Replace(")", string.Empty, StringComparison.Ordinal);
        // Groupe de diffusion collé à la fin, en capitales : « Dune-GRP » (mais « Spider-Man » reste entier).
        title = Group().Replace(title, string.Empty);
        return (title.Trim(' ', '-', ':', ',', '.'), year);
    }

    /// <summary>Texte comparable : minuscules, sans accents ni ponctuation, « & » lu « et ».</summary>
    public static string Normalize(string text)
    {
        var decomposed = text.ToLowerInvariant()
            .Replace("&", " et ", StringComparison.Ordinal)
            .Replace("œ", "oe", StringComparison.Ordinal)
            .Replace("æ", "ae", StringComparison.Ordinal)
            .Normalize(NormalizationForm.FormKD);
        var builder = new StringBuilder(decomposed.Length);
        foreach (var c in decomposed)
        {
            var category = CharUnicodeInfo.GetUnicodeCategory(c);
            if (category == UnicodeCategory.NonSpacingMark)
            {
                continue;
            }

            builder.Append(char.IsLetterOrDigit(c) ? c : ' ');
        }

        return Spaces().Replace(builder.ToString(), " ").Trim();
    }

    /// <summary>Ressemblance de deux titres, de 0 à 1 : mots en commun ou orthographe proche.</summary>
    public static double Similarity(string a, string b)
    {
        var x = Normalize(a);
        var y = Normalize(b);
        if (x.Length == 0 || y.Length == 0)
        {
            return 0;
        }

        if (x == y)
        {
            return 1;
        }

        var left = x.Split(' ').ToHashSet();
        var right = y.Split(' ').ToHashSet();
        var dice = 2.0 * left.Intersect(right).Count() / (left.Count + right.Count);
        var spelling = 1.0 - ((double)Levenshtein(x, y) / Math.Max(x.Length, y.Length));
        // « Dune Part One » contient « Dune » : proche, mais moins qu'un titre identique.
        var (shorter, longer) = left.Count <= right.Count ? (left, right) : (right, left);
        var contained = shorter.IsSubsetOf(longer) ? 0.7 + (0.25 * shorter.Count / longer.Count) : 0;
        return Math.Max(Math.Max(dice, spelling), contained);
    }

    private static bool Generic(string name) => GenericName().IsMatch(name.Trim());

    private static int Levenshtein(string a, string b)
    {
        var previous = new int[b.Length + 1];
        var current = new int[b.Length + 1];
        for (var j = 0; j <= b.Length; j++)
        {
            previous[j] = j;
        }

        for (var i = 1; i <= a.Length; i++)
        {
            current[0] = i;
            for (var j = 1; j <= b.Length; j++)
            {
                var cost = a[i - 1] == b[j - 1] ? 0 : 1;
                current[j] = Math.Min(Math.Min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }

            (previous, current) = (current, previous);
        }

        return previous[b.Length];
    }

    [GeneratedRegex(@"\[[^\]]*\]|\{[^}]*\}")]
    private static partial Regex Brackets();

    [GeneratedRegex(@"\b(?:[A-Za-z]\.){2,}")]
    private static partial Regex Acronym();

    [GeneratedRegex(@"\s+")]
    private static partial Regex Spaces();

    [GeneratedRegex(@"(?<![0-9])(19[0-9]{2}|20[0-9]{2})(?![0-9])")]
    private static partial Regex Years();

    [GeneratedRegex(@"^(s\d{1,2}([e-]\S*)?|e\d{1,3}|\d{1,2}x\d{2,3})$", RegexOptions.IgnoreCase)]
    private static partial Regex Episode();

    [GeneratedRegex(@"^\d{3,4}[pi]$", RegexOptions.IgnoreCase)]
    private static partial Regex Resolution();

    [GeneratedRegex(@"-[A-Z0-9]{2,12}$")]
    private static partial Regex Group();

    [GeneratedRegex(@"^(movie|film|video|vid[eé]o|sample|main|feature|title\d*|vts_\d+_\d+|[a-z0-9]{1,2})$", RegexOptions.IgnoreCase)]
    private static partial Regex GenericName();
}
