const galleryControls = document.querySelector('.gallery-controls');

if (galleryControls) {
    const buttons = [...galleryControls.querySelectorAll('button')];
    const panels = buttons.map(button => document.getElementById(button.getAttribute('aria-controls')));

    function showView(activeIndex) {
        buttons.forEach((button, index) => {
            const active = index === activeIndex;
            button.setAttribute('aria-pressed', String(active));
            panels[index].hidden = !active;
            panels[index].classList.toggle('is-entering', active);
        });
    }

    buttons.forEach((button, index) => button.addEventListener('click', () => showView(index)));
    showView(0);
    galleryControls.hidden = false;
}

function openLinkedGuide() {
    const guide = document.getElementById(window.location.hash.slice(1));
    if (guide instanceof HTMLDetailsElement && guide.classList.contains('guide')) {
        guide.open = true;
    }
}

window.addEventListener('hashchange', openLinkedGuide);
openLinkedGuide();
