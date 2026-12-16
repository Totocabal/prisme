/* Prisme Métadonnées : bouton « Rechercher les métadonnées avec Prisme » sur la fiche d'un élément. */
(function () {
    'use strict';
    if (window.__prismeClient) { return; }
    window.__prismeClient = true;

    var TITLE = 'Rechercher les métadonnées avec Prisme';

    function itemId() {
        var match = (location.hash + location.search).match(/[?&]id=([0-9a-f]{32}|[0-9a-f-]{36})/i);
        return match ? match[1] : null;
    }

    function serverBase() {
        try {
            if (window.ApiClient && typeof window.ApiClient.serverAddress === 'function') {
                return window.ApiClient.serverAddress().replace(/\/$/, '');
            }
        } catch (e) { /* on retombe sur l'adresse de la page */ }
        var index = location.pathname.toLowerCase().indexOf('/web');
        return location.origin + (index > 0 ? location.pathname.substring(0, index) : '');
    }

    function token() {
        try {
            if (window.ApiClient && typeof window.ApiClient.accessToken === 'function' && window.ApiClient.accessToken()) {
                return window.ApiClient.accessToken();
            }
            var credentials = JSON.parse(localStorage.getItem('jellyfin_credentials') || '{}');
            var server = (credentials.Servers || [])[0];
            return server ? server.AccessToken : null;
        } catch (e) {
            return null;
        }
    }

    function toast(text) {
        var el = document.createElement('div');
        el.textContent = text;
        el.style.cssText = 'position:fixed;left:50%;bottom:48px;transform:translateX(-50%);z-index:99999;' +
            'padding:12px 20px;border-radius:12px;font-size:15px;color:#f0f3ff;' +
            'background:rgba(17,20,28,.82);border:1px solid rgba(255,255,255,.14);backdrop-filter:blur(14px);' +
            '-webkit-backdrop-filter:blur(14px);box-shadow:0 10px 30px rgba(0,0,0,.45);transition:opacity .3s';
        document.body.appendChild(el);
        setTimeout(function () { el.style.opacity = '0'; }, 2600);
        setTimeout(function () { el.remove(); }, 3000);
    }

    function run(id, button) {
        var auth = token();
        if (!auth) { toast('Prisme : session introuvable, reconnecte-toi.'); return; }
        button.disabled = true;
        button.style.opacity = '0.5';
        toast('Prisme : recherche en cours…');
        fetch(serverBase() + '/Prisme/Items/' + id + '/Enrich', {
            method: 'POST',
            headers: { 'Authorization': 'MediaBrowser Token="' + auth + '"', 'Accept': 'application/json' }
        }).then(function (response) {
            if (response.status === 401 || response.status === 403) { throw new Error('admin'); }
            if (!response.ok) { throw new Error(String(response.status)); }
            return response.json();
        }).then(function (result) {
            toast('Prisme : ' + (result.message || 'terminé'));
            if (result.changed) { setTimeout(function () { location.reload(); }, 1400); }
        }).catch(function (error) {
            toast(error.message === 'admin'
                ? 'Prisme : réservé aux administrateurs.'
                : 'Prisme : échec (voir les journaux du serveur).');
        }).finally(function () {
            button.disabled = false;
            button.style.opacity = '';
        });
    }

    function addButton() {
        var id = itemId();
        if (!id) { return; }
        var pages = document.querySelectorAll('.itemDetailPage');
        var page = null;
        for (var i = 0; i < pages.length; i++) {
            if (!pages[i].classList.contains('hide')) { page = pages[i]; }
        }
        var container = page && page.querySelector('.mainDetailButtons');
        if (!container) { return; }
        var existing = container.querySelector('.btnPrisme');
        if (existing) {
            existing.setAttribute('data-id', id);
            return;
        }

        var button = document.createElement('button');
        button.type = 'button';
        button.className = 'button-flat btnPrisme detailButton emby-button';
        button.title = TITLE;
        button.setAttribute('aria-label', TITLE);
        button.setAttribute('data-id', id);
        button.innerHTML = '<div class="detailButton-content">' +
            '<span class="material-icons detailButton-icon auto_awesome" aria-hidden="true"></span></div>';
        button.addEventListener('click', function () { run(button.getAttribute('data-id'), button); });
        container.appendChild(button);
    }

    new MutationObserver(addButton).observe(document.body, { childList: true, subtree: true });
    window.addEventListener('hashchange', addButton);
    addButton();
})();
