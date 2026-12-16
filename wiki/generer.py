"""Génère les pages statiques à partir de Prisme-source-du-wiki.md.

Installer markdown-it-py==4.0.0, puis lancer python3 wiki/generer.py.
"""
from html import escape
from pathlib import Path
import re
from unicodedata import normalize

from markdown_it import MarkdownIt


ROOT = Path(__file__).resolve().parents[1]
SITE = ROOT / 'site'
SOURCE = Path(__file__).with_name('Prisme-source-du-wiki.md')
BASE_URL = 'https://cabalgames.fr/prisme/'
JELLYFIN = 'https://jellyfin.org/docs'

md = MarkdownIt('commonmark', {'html': False}).enable('table')
sections = {}
for match in re.finditer(r'^#{2,3} (\d+(?:\.\d+)?)\.? ([^\n]+)\n(.*?)(?=^#{2,3} |\Z)',
                         SOURCE.read_text(), re.M | re.S):
    number, title, body = match.groups()
    content = body.strip().removesuffix('---').strip()
    if content:
        sections[number] = title, content


def slug(title):
    unaccented = normalize('NFKD', title).encode('ascii', 'ignore').decode().lower()
    return re.sub(r'[^a-z0-9]+', '-', unaccented).strip('-')


def source(number):
    return sections[number][1]


def part(title, content):
    return f'\n\n## {title}\n\n{content.strip()}\n'


def table(headers, rows):
    return '\n'.join([
        '| ' + ' | '.join(headers) + ' |',
        '| ' + ' | '.join('---' for _ in headers) + ' |',
        *['| ' + ' | '.join(row) + ' |' for row in rows],
    ])


def official(path=''):
    return f'[Documentation officielle de Jellyfin]({JELLYFIN}/{path})'


def render_markdown(content):
    tokens = md.parse(content)
    for index, token in enumerate(tokens):
        if token.type == 'heading_open':
            token.attrSet('id', slug(tokens[index + 1].content))
        if token.type == 'th_open':
            token.attrSet('scope', 'col')
    rendered = md.renderer.render(tokens, md.options, {})
    return rendered.replace(
        '<table>', '<div class="wiki-table" role="region" aria-label="Tableau de référence" tabindex="0"><table>'
    ).replace('</table>', '</table></div>')


CHAPTERS = [
    ('presentation', 'Présentation', 'Comprendre le rôle du serveur, du web, du plugin et des applis.'),
    ('installation', 'Installation', 'Installer Prisme sur Mac, créer le premier compte et retrouver l’adresse du serveur.'),
    ('administration', 'Administration', 'Retrouver chaque écran et chaque réglage du menu d’administration.'),
    ('plugin', 'Plugin', 'Configurer les métadonnées, l’identification et les tâches planifiées.'),
    ('applis', 'Applis', 'Parcourir la médiathèque sur TV et Android, et retrouver tes favoris.'),
    ('depannage', 'Dépannage', 'Identifier les causes possibles et retrouver le réglage à modifier.'),
]


def output(path, title, intro, content, chapter=None, group=None, toc=(), extra=''):
    is_index = path == 'wiki.html'
    prefix = '' if is_index else '../'
    links = ''.join(
        f'<li><a href="{prefix}wiki/{key}.html"'
        f'{"" if key != chapter or group else " aria-current=\"page\""}>{label}</a></li>'
        for key, label, _ in CHAPTERS
    )
    local_links = ''.join(f'<li><a href="#{escape(slug(label))}">{escape(label)}</a></li>' for label in toc)
    local_nav = (f'<nav class="wiki-toc" aria-label="Sur cette page"><h2>Sur cette page</h2>'
                 f'<ul>{local_links}</ul></nav>') if local_links else ''
    breadcrumb = 'Wiki Prisme' if is_index else f'<a href="{prefix}wiki.html">Wiki</a>'
    if group:
        breadcrumb += f' <span aria-hidden="true">/</span> <a href="administration.html">Administration</a>'
    desc = escape(intro, quote=True)
    layout = 'wiki-root' if is_index else 'wiki-layout'
    html = f'''<!doctype html>
<html lang="fr">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="theme-color" content="#0a0c15">
  <title>{escape(title)} · Wiki Prisme</title>
  <meta name="description" content="{desc}">
  <link rel="canonical" href="{BASE_URL}{path}">
  <link rel="icon" href="{prefix}media/prisme.svg" type="image/svg+xml">
  <link rel="stylesheet" href="{prefix}prisme.css?v=3">
  <link rel="stylesheet" href="{prefix}wiki.css?v=2">
</head>
<body>
  <a class="skip" href="#contenu">Aller au contenu</a>
  <header class="top wrap">
    <a class="brand" href="{prefix}./" aria-label="Prisme, accueil"><img src="{prefix}media/prisme.svg" width="32" height="32" alt=""><span>PRISME</span></a>
    <nav aria-label="Navigation principale">
      <a href="{prefix}./#installation">Installation</a>
      <a href="{prefix}wiki.html"{' aria-current="page"' if is_index else ''}>Wiki</a>
      <a class="nav-download" href="{prefix}./#telechargements">Télécharger <span aria-hidden="true">↓</span></a>
    </nav>
  </header>
  <main id="contenu">
    <header class="wiki-hero">
      <div class="wrap">
        <p class="platforms">{breadcrumb}</p>
        <h1>{escape(title)}</h1>
        <p>{escape(intro)}</p>
      </div>
    </header>
    <div class="wrap {layout}">
      {'' if is_index else f'<aside class="wiki-aside"><nav class="wiki-toc" aria-label="Chapitres du wiki"><h2>Chapitres</h2><ul>{links}</ul></nav>{local_nav}</aside>'}
      <article class="wiki-content">
{content}
{extra}
      </article>
    </div>
  </main>
  <footer class="wrap footer"><a href="{prefix}./">Retour à Prisme</a><a href="{prefix}./#sources">Sources et licences</a><a href="https://github.com/Totocabal/prisme">Code source et assistance sur GitHub ↗</a></footer>
</body>
</html>
'''
    target = SITE / path
    target.parent.mkdir(exist_ok=True)
    target.write_text('\n'.join(line.rstrip() for line in html.splitlines()) + '\n')


def chapter(key, markdown, toc=()):
    _, title, intro = next(entry for entry in CHAPTERS if entry[0] == key)
    output(f'wiki/{key}.html', title, intro, render_markdown(markdown), chapter=key, toc=toc)


def admin(title, group, purpose, screen, controls, effects='À compléter.', notes='À compléter.'):
    path = f'administration-{slug(title)}.html'
    access = f'Menu du compte → **Administration** → **{title}**.'
    if group and group != 'Comptes':
        access = f'Menu du compte → **Administration** → **{group}** → **{title}**.'
    headings = ('À quoi ça sert', 'Où la trouver', 'Ce qu’on voit à l’écran',
                'Réglages et boutons', 'Effet dans les applis', 'Bon à savoir')
    body = ''.join(part(label, value) for label, value in zip(
        headings, (purpose, access, screen, controls, effects, notes), strict=True
    ))
    output(f'wiki/{path}', title, 'Administration Prisme' + (f' · {group}' if group else ''),
           render_markdown(body), chapter='administration', group=True, toc=headings)
    return f'[{title}]({path})'


def settings(rows):
    return table(('Réglage ou bouton', 'Effet'), rows)


version = '''Ce wiki décrit **Prisme 2.4.0** (macOS, web et plugin), **Prisme TV 0.12.1** et **Prisme Mobile 0.6.1**.
Les APK proposés actuellement sur la [page de téléchargement](./#telechargements) sont **TV 0.12.0** et **Mobile 0.5.0**.
Certains écrans ou réglages présentés ici peuvent donc manquer dans ces APK.'''

cards = '<div class="wiki-cards">' + ''.join(
    f'<a class="card" href="wiki/{key}.html"><h2>{label} <span aria-hidden="true">↗</span></h2><p>{intro}</p></a>'
    for key, label, intro in CHAPTERS
) + '</div>'
output('wiki.html', 'Wiki Prisme', 'Le guide de la médiathèque, de la première connexion aux réglages du serveur.',
       f'<aside class="notice wiki-versions" aria-label="Versions documentées">{render_markdown(version)}</aside>{cards}')

chapter('presentation', source('1') + part('Glossaire', source('12')), ('Glossaire',))
installation = source('2').replace(
    'Administration > Prisme > Clés de services', '[Administration → Prisme → Clés de services](administration-cles-de-services.html)'
)
chapter('installation', installation + part('Fichiers et guides', '''- [Télécharger Prisme](../#telechargements)
- [Consulter les guides d’installation](../#installation)'''), ('Fichiers et guides',))

apps = (
    '> Versions décrites : Prisme TV 0.12.1 et Prisme Mobile 0.6.1. Consulte les [versions des APK disponibles](../wiki.html).'
    + part('Prisme TV', source('10.1').replace('réglées dans Catégories des applis', 'réglées dans [Catégories des applis](administration-categories-des-applis.html)'))
    + part('Prisme Mobile', source('10.2'))
    + part('Favoris', source('10.3'))
)
chapter('applis', apps, ('Prisme TV', 'Prisme Mobile', 'Favoris'))

troubleshooting = source('11')
for label in ('Clés de services', 'Recommandations', 'À corriger', 'Identification', 'Catégories des applis'):
    troubleshooting = re.sub(
        rf'(\|[^|]*\|[^|]*\| )({label})(?=[ :;])',
        rf'\1[\2](administration-{slug(label)}.html)', troubleshooting
    )
chapter('depannage', troubleshooting)

plugin_sections = []
plugin_numbers = sorted(
    (number for number in sections if number.startswith('7.')),
    key=lambda number: int(number.split('.')[1]),
)
for number in plugin_numbers:
    title = (sections[number][0].replace('*(2.4.0)*', '(2.4.0)')
             .removesuffix(' (à mettre en avant dans le wiki)'))
    content = (source(number)
               .replace('Voir 5.3.', 'Voir [Identification](administration-identification.html).')
               .replace('voir partie 8', 'voir [Tâches planifiées Prisme](#taches-planifiees-prisme)')
               .replace('Administration > Prisme > Clés de services',
                        '[Administration → Prisme → Clés de services](administration-cles-de-services.html)'))
    plugin_sections.append((title, content))
chapter('plugin', source('7') + ''.join(part(title, content) for title, content in plugin_sections)
        + part('Tâches planifiées Prisme', source('8')), [title for title, _ in plugin_sections] + ['Tâches planifiées Prisme'])

dashboard, standard_dashboard = source('4').split('En dessous,', 1)
dashboard_intro, dashboard_table = dashboard.split('\n\n', 1)
dashboard_link = admin('État du serveur', '', 'Consulte l’état de la médiathèque, des lectures et des services.',
                       dashboard_intro + '\n\nEn dessous,' + standard_dashboard.split('Boutons')[0],
                       dashboard_table + '\n\n' + settings([
                           ('**Redémarrer**', 'Redémarre le serveur après confirmation.'),
                           ('**Arrêter**', 'Arrête le serveur après confirmation.'),
                       ]), 'Arrêter le serveur interrompt les lectures en cours.',
                       'La carte **Médiathèque** lance aussi la tâche **Compléter les métadonnées**.')

library_fix = source('5.2')
fix_screen, fix_actions = library_fix.split('Chaque ligne', 1)
identify = source('5.3')
identify_details, identify_screen = identify.split('**Écran**', 1)
identify_screen, identify_notes = identify_screen.split('**Bon à savoir**', 1)
categories = source('6.2')
categories_details, category_effects = categories.split('**Effet dans les applis**', 1)
recommendations, recommendation_effects = source('6.3').split('**Effet dans les applis**', 1)
sagas = source('6.4')
saga_intro, saga_controls = sagas.split('\n\n', 1)
saga_controls, saga_effects = saga_controls.split('\n\nLes applis', 1)
service_keys, service_privacy = source('6.1').split('**Confidentialité**', 1)

groups = {
    'Médiathèque': [
        admin('Médiathèques', 'Médiathèque', 'Ajoute, supprime et règle tes médiathèques.', source('5.1'),
              settings([('Dossiers, type de contenu, langue et fournisseurs', 'Règlent le contenu et les métadonnées.'),
                        ('Scan de toutes les médiathèques', 'Analyse les médiathèques.')]),
              notes=official('general/server/libraries/')),
        admin('À corriger', 'Médiathèque', 'Repère les films, séries et sagas auxquels il manque une image.',
              'Les lignes montrent une vignette, le titre et deux boutons.\n\n' + fix_screen.split('| Onglet')[0].split('**Écran** : ')[1],
              settings([('**Chercher**', 'Demande au serveur seulement les images manquantes de cette fiche (« Recherche… » pendant l’opération).'),
                        ('**Images**', 'Ouvre l’éditeur d’images avec la [recherche par titre](administration-editeur-de-metadonnees.html).'),
                        ('**Afficher plus (N restants)**', 'Affiche le prochain paquet de 60.')]),
              '| Onglet' + fix_screen.split('| Onglet', 1)[1],
              fix_actions[fix_actions.index('Quand tout est complet'):]),
        admin('Identification', 'Médiathèque', 'Vérifie que chaque film ou série correspond bien à son fichier. Fonction ajoutée en 2.4.0.',
              identify_screen.removeprefix(' :').strip(),
              settings([('**Vérifier toute la bibliothèque**', 'Lance la tâche **Vérifier l’identification des films et séries**.'),
                        ('**Choisir**', 'Réactualise la fiche et ses images depuis TMDb.'),
                        ('**Garder la fiche actuelle** ou **Ignorer**', 'Retire le titre des éléments signalés.'),
                        ('**Autre titre à chercher (avec l’année si besoin)** et **Chercher**', 'Remplace les propositions par les résultats du nouveau titre.')]),
              'Quand Prisme identifie un titre, Jellyfin reprend la fiche et les images TMDb.',
              identify_details.split('**Principe** :', 1)[1].strip() + '\n\n' + identify_notes.removeprefix(' :').strip()),
        admin('Éditeur de métadonnées', 'Médiathèque', 'Modifie et verrouille les champs d’une fiche.', source('5.4'),
              settings([('Titre, résumé, genres, étiquettes, classification et identifiants', 'Modifient les informations de la fiche.'),
                        ('**Rechercher un film, une série ou une saga**', 'Cherche les images par titre sur TMDb.'),
                        ('**Cette fiche**', 'Propose les images liées à la fiche ouverte.')]),
              'Les applis utilisent ces fiches et leurs images.',
              official('general/server/metadata/')),
        admin('Langue des métadonnées', 'Médiathèque', source('5.5'), 'Les préférences de langue et de pays.',
              settings([('Langue et pays', source('5.5'))]), notes=official('general/server/metadata/')),
        admin('Présentation', 'Médiathèque', source('5.6'), source('5.6'), 'À compléter.',
              notes=official('general/server/libraries/')),
    ],
    'Prisme': [
        admin('Clés de services', 'Prisme', 'Ajoute des fonctions facultatives via TMDb, Gemini et OMDb.',
              service_keys,
              settings([('**Obtenir une clé**', 'Ouvre le site du service.'),
                        ('**Clé API** ou **Nouvelle clé**', 'Saisis une clé. Laisse vide pour garder la clé actuelle.'),
                        ('**Modèle** (Gemini)', 'Choisit le modèle des recommandations et traductions.'),
                        ('**Tester**', 'Essaie la clé saisie ou enregistrée.'),
                        ('**Enregistrer**', 'Enregistre les réglages.'),
                        ('**Retirer la clé**', 'Supprime la clé de ce service.')]),
              'Les clés restent sur le serveur. Les applis ne les reçoivent jamais.',
              service_privacy.removeprefix(' :').strip()),
        admin('Catégories des applis', 'Prisme', 'Compose le menu de la TV, du mobile et du web.',
              categories_details.split('**Écran** :', 1)[1].split('**Fenêtre', 1)[0].strip(),
              categories_details.split('**Fenêtre d\'une catégorie** :', 1)[1].strip()
              + '\n\n' + settings([
                  ('**Monter** / **Descendre** ou poignée', 'Change l’ordre du menu.'),
                  ('**Ajouter une catégorie** / **Modifier**', 'Ouvre les champs de la catégorie.'),
                  ('**Enregistrer**', 'Applique la liste à la prochaine ouverture des applis.'),
                  ('**Annuler**', 'Annule la modification.'),
                  ('**Revenir aux catégories de départ**', 'Remplace les catégories par Films, Séries et Jeunesse après confirmation.'),
              ]), category_effects.removeprefix(' :').strip(),
              'Les catégories de départ suivent les médiathèques tant qu’aucune configuration n’est enregistrée.'),
        admin('Recommandations', 'Prisme', 'Propose des titres d’après l’historique de chaque compte.', recommendations,
              settings([('**Proposer des recommandations aux applis**', 'Active ou coupe les recommandations.'),
                        ('**Vider le cache**', 'Les prochaines demandes interrogeront de nouveau Gemini.')]),
              recommendation_effects.removeprefix(' :').strip(),
              'Une clé Gemini est nécessaire. Consulte [Clés de services](administration-cles-de-services.html).'),
        admin('Sagas et ajouts récents', 'Prisme', 'Choisis comment apparaissent les collections et les nouveautés.',
              saga_intro, saga_controls, 'Les applis' + saga_effects,
              'Une date déjà présente dans les métadonnées a priorité.'),
        admin('Métadonnées automatiques', 'Prisme', 'Identifie et complète les fiches, puis uniformise les genres et le public des films.',
              'La page du [plugin Prisme Métadonnées](plugin.html) suit les étapes Identifier, Compléter et Uniformiser.',
              'Consulte les [réglages du plugin, étape par étape](plugin.html).',
              'Les fiches complétées apparaissent dans les applis.', 'Un champ verrouillé reste intact.'),
    ],
}

STD = {
    'Lecture': [
        ('Transcodage', 'Règle l’accélération matérielle et la qualité du transcodage.', 'Accélération matérielle et qualité.', 'general/post-install/transcoding/hardware-acceleration/'),
        ('Reprise', 'Règle les seuils de « Continuer à regarder ».', 'Seuils de reprise.', ''),
        ('Streaming', 'Règle les débits.', 'Débits.', ''),
        ('Vignettes de navigation', 'Affiche des images quand tu avances dans une vidéo.', 'Images sur la barre de progression et chapitres à intervalle régulier pour les vidéos sans chapitres.', 'general/server/tasks/'),
        ('Appareils', 'Consulte les appareils.', 'Liste des appareils.', ''),
    ],
    'Comptes': [
        ('Utilisateurs', 'Gère les comptes et leurs accès.', 'Comptes, mots de passe, accès aux médiathèques et contrôle parental.', 'general/server/users/'),
    ],
    'Système': [
        ('Général', 'Règle les informations générales du serveur.', 'Nom du serveur, langue et chemins.', ''),
        ('Réseau', 'Règle les ports et l’accès distant.', 'Ports et accès distant.', 'general/networking/'),
        ('Tâches planifiées', 'Consulte les tâches du serveur et les tâches Prisme.', '[Tâches planifiées Prisme](plugin.html#taches-planifiees-prisme).', 'general/server/tasks/'),
        ('Activité', 'Consulte l’activité du serveur.', 'À compléter.', ''),
        ('Journaux', 'Consulte les journaux du serveur.', 'À compléter.', ''),
        ('Sauvegardes', 'Retrouve les sauvegardes du serveur.', 'À compléter.', 'general/administration/backup-and-restore/'),
    ],
    'Avancé': [
        ('Extensions', 'Gère les extensions et ouvre leur page de réglages.', 'Extensions installées, dont [Prisme Métadonnées](plugin.html).', 'general/server/plugins/'),
        ('Clés API', 'Ouvre la gestion des clés API de Jellyfin.', 'À compléter.', ''),
        ('Personnalisation', 'Personnalise la page de connexion.', 'Textes et styles de la page de connexion.', ''),
        ('Compatibilité Kodi', 'Règle la compatibilité des fichiers NFO.', 'Fichiers NFO.', 'general/server/metadata/'),
        ('TV en direct', 'Ouvre les réglages de la TV en direct.', 'À compléter.', 'general/server/live-tv/'),
        ('Enregistrements', 'Ouvre les réglages des enregistrements.', 'À compléter.', 'general/server/live-tv/'),
    ],
}
for group, entries in STD.items():
    groups[group] = [
        admin(title, group, purpose, screen,
              settings([('Réglages Jellyfin', screen)]) if screen != 'À compléter.' else screen,
              notes='Écran standard de Jellyfin. ' + official(doc))
        for title, purpose, screen, doc in entries
    ]

admin_body = source('3').split('| Section', 1)[0].strip()
admin_body += '\n\n' + dashboard_link
for label, entries in groups.items():
    admin_body += part(label, '\n'.join(f'- {entry}' for entry in entries))
admin_body += '\n\n' + 'Quand le plugin' + source('3').split('Quand le plugin', 1)[1]
chapter('administration', admin_body, list(groups))
