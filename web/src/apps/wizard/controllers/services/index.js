import loading from 'components/loading/loading';
import globalize from 'lib/globalize';
import { ServerConnections } from 'lib/jellyfin-apiclient';
import Dashboard from 'utils/dashboard';

import 'elements/emby-button/emby-button';
import 'elements/emby-input/emby-input';

/** Les routes du plugin sont ouvertes tant que l'assistant n'est pas terminé, comme /Startup. */
export function isServicesStepAvailable(apiClient) {
    return apiClient.getJSON(apiClient.getUrl('Prisme/Admin/Services')).then(() => true, () => false);
}

function typedKeys(page) {
    const keys = {};
    page.querySelectorAll('.prismeWizardService').forEach(block => {
        const value = block.querySelector('.prismeWizardKey').value.trim();
        if (value) keys[block.dataset.field] = value;
    });
    return keys;
}

// « Plus tard » tant que rien n'est saisi : passer l'étape est le choix par défaut.
function refreshButtons(page) {
    page.querySelectorAll('.prismeWizardService').forEach(block => {
        block.querySelector('.prismeWizardTest').disabled = !block.querySelector('.prismeWizardKey').value.trim();
    });
    page.querySelector('.prismeWizardNextLabel').textContent =
        globalize.translate(Object.keys(typedKeys(page)).length ? 'Next' : 'PrismeWizardLater');
}

function test(block) {
    const apiClient = ServerConnections.currentApiClient();
    const result = block.querySelector('.prismeWizardResult');
    const button = block.querySelector('.prismeWizardTest');
    button.disabled = true;
    result.textContent = globalize.translate('PrismeAdminTesting');
    result.classList.remove('prismeWizardResult-ok', 'prismeWizardResult-error');
    apiClient.ajax({
        type: 'POST',
        url: apiClient.getUrl(`Prisme/Admin/Services/${block.dataset.service}/Test`),
        data: JSON.stringify({ ApiKey: block.querySelector('.prismeWizardKey').value.trim() }),
        contentType: 'application/json',
        dataType: 'json'
    }).then(response => {
        result.textContent = response.Message;
        result.classList.add(response.Ok ? 'prismeWizardResult-ok' : 'prismeWizardResult-error');
    }, () => {
        result.textContent = globalize.translate('PrismeAdminTestFailed');
        result.classList.add('prismeWizardResult-error');
    }).finally(() => {
        button.disabled = false;
    });
}

function save(page) {
    const keys = typedKeys(page);
    if (!Object.keys(keys).length) {
        Dashboard.navigate('wizard/remoteaccess');
        return;
    }

    loading.show();
    const apiClient = ServerConnections.currentApiClient();
    apiClient.ajax({
        type: 'POST',
        url: apiClient.getUrl('Prisme/Admin/Services'),
        data: JSON.stringify(keys),
        contentType: 'application/json'
    }).then(() => {
        loading.hide();
        Dashboard.navigate('wizard/remoteaccess');
    }, () => {
        loading.hide();
        Dashboard.alert(globalize.translate('PrismeAdminPluginMissing'));
    });
}

export default function (view) {
    view.querySelector('.wizardServicesForm').addEventListener('submit', e => {
        e.preventDefault();
        save(view);
    });
    view.querySelectorAll('.prismeWizardService').forEach(block => {
        block.querySelector('.prismeWizardKey').addEventListener('input', () => {
            block.querySelector('.prismeWizardResult').textContent = '';
            refreshButtons(view);
        });
        block.querySelector('.prismeWizardTest').addEventListener('click', () => test(block));
    });
    view.addEventListener('viewshow', function () {
        document.querySelector('.skinHeader').classList.add('noHomeButtonHeader');
        refreshButtons(view);
    });
    view.addEventListener('viewhide', function () {
        document.querySelector('.skinHeader').classList.remove('noHomeButtonHeader');
    });
}
