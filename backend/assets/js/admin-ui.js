document.addEventListener('DOMContentLoaded', () => {
    const sidebar = document.querySelector('.sidebar');
    const main = document.querySelector('.main');

    if (sidebar && main) {
        sidebar.id = 'admin-sidebar';
        const mobileQuery = window.matchMedia('(max-width: 760px)');
        sidebar.inert = mobileQuery.matches;

        const menuButton = document.createElement('button');
        menuButton.type = 'button';
        menuButton.className = 'admin-menu-toggle';
        menuButton.setAttribute('aria-label', 'Open navigation menu');
        menuButton.setAttribute('aria-controls', sidebar.id);
        menuButton.setAttribute('aria-expanded', 'false');
        menuButton.innerHTML = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 6h16M4 12h16M4 18h16"/></svg>';
        main.querySelector('header')?.prepend(menuButton);

        const overlay = document.createElement('button');
        overlay.type = 'button';
        overlay.className = 'sidebar-overlay';
        overlay.setAttribute('aria-label', 'Close navigation menu');
        document.body.append(overlay);

        const logoutLink = document.createElement('a');
        logoutLink.href = 'logout.php';
        logoutLink.className = 'admin-logout';
        logoutLink.textContent = 'Logout';
        sidebar.append(logoutLink);

        const setMenuOpen = (open) => {
            document.body.classList.toggle('sidebar-open', open);
            sidebar.inert = mobileQuery.matches && !open;
            menuButton.setAttribute('aria-expanded', String(open));
            menuButton.setAttribute('aria-label', open ? 'Close navigation menu' : 'Open navigation menu');
        };

        mobileQuery.addEventListener('change', (event) => {
            setMenuOpen(false);
            sidebar.inert = event.matches;
        });

        menuButton.addEventListener('click', () => {
            setMenuOpen(menuButton.getAttribute('aria-expanded') !== 'true');
        });
        overlay.addEventListener('click', () => setMenuOpen(false));
        sidebar.querySelectorAll('a').forEach((link) => {
            link.addEventListener('click', () => setMenuOpen(false));
        });
        document.addEventListener('keydown', (event) => {
            if (event.key === 'Escape') setMenuOpen(false);
        });
    }

    document.querySelectorAll('.password-toggle').forEach((button) => {
        const input = button.parentElement.querySelector('input');
        if (!input) return;

        button.addEventListener('click', () => {
            const visible = input.type === 'password';
            input.type = visible ? 'text' : 'password';
            button.setAttribute('aria-pressed', String(visible));
            button.setAttribute('aria-label', visible ? 'Hide password' : 'Show password');
        });
    });
});
