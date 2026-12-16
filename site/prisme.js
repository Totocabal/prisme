function openLinkedGuide() {
    const guide = document.getElementById(window.location.hash.slice(1));
    if (guide instanceof HTMLDetailsElement && guide.classList.contains('guide')) {
        guide.open = true;
    }
}

window.addEventListener('hashchange', openLinkedGuide);
openLinkedGuide();

const motionPreference = window.matchMedia('(prefers-reduced-motion: reduce)');

if (!motionPreference.matches && 'IntersectionObserver' in window) {
    const observer = new IntersectionObserver(entries => {
        for (const entry of entries) {
            if (entry.isIntersecting) {
                entry.target.classList.add('is-revealed');
                observer.unobserve(entry.target);
            }
        }
    }, { threshold: 0.1 });

    document.querySelectorAll('[data-reveal]').forEach(element => {
        if (element.getBoundingClientRect().top >= window.innerHeight) {
            observer.observe(element);
        }
    });
}
