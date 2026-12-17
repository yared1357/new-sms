const initializeAdminUi = () => {
    const formatExpiryDuration = (totalSeconds) => {
        const seconds = Math.abs(totalSeconds);
        const days = Math.floor(seconds / 86400);
        const hours = Math.floor((seconds % 86400) / 3600);
        const minutes = Math.floor((seconds % 3600) / 60);
        if (days > 0) return `${days}d ${hours}h`;
        if (hours > 0) return `${hours}h ${minutes}m`;
        return `${minutes}m`;
    };

    const updateExpiryCountdowns = () => {
        const now = Math.floor(Date.now() / 1000);
        document.querySelectorAll('[data-expiry-badge]').forEach((badge) => {
            const subscriptionStatus = badge.dataset.subscriptionStatus;
            if (subscriptionStatus === 'suspended' || subscriptionStatus === 'pending') return;

            const secondsRemaining = Number(badge.dataset.expiryUntil) - now;
            if (subscriptionStatus === 'expired' && secondsRemaining > 0) {
                const label = badge.querySelector('[data-expiry-label]');
                const countdown = badge.querySelector('[data-expiry-countdown]');
                if (label) label.textContent = 'Expired';
                if (countdown) countdown.textContent = 'Marked expired';
                return;
            }

            const expired = subscriptionStatus === 'expired' || secondsRemaining <= 0;
            const expiring = !expired && secondsRemaining <= 7 * 86400;
            const state = expired ? 'expired' : (expiring ? 'expiring' : 'active');
            badge.className = `expiry-badge expiry-${state}`;
            const row = badge.closest('tr');
            if (row) row.dataset.expiryFilter = state;

            const label = badge.querySelector('[data-expiry-label]');
            const countdown = badge.querySelector('[data-expiry-countdown]');
            if (label) label.textContent = expired ? 'Expired' : (expiring ? 'Expiring soon' : 'Active');
            if (countdown) {
                const duration = formatExpiryDuration(secondsRemaining);
                countdown.textContent = expired ? `Expired ${duration} ago` : `${duration} left`;
            }
        });

        const filterForm = document.querySelector('.subscription-toolbar[data-current-status]');
        const subscriptionTable = document.getElementById('subscription-table');
        const subscriptionRows = subscriptionTable?.querySelectorAll('tbody tr[data-expiry-filter]');
        if (filterForm && subscriptionRows) {
            const selectedStatus = filterForm.dataset.currentStatus;
            let visibleCount = 0;
            subscriptionRows.forEach((row) => {
                row.hidden = selectedStatus !== 'all' && row.dataset.expiryFilter !== selectedStatus;
                if (!row.hidden) visibleCount += 1;
            });
            const emptyRow = subscriptionTable.querySelector('[data-subscription-empty]');
            if (emptyRow) emptyRow.hidden = visibleCount > 0;
        }
    };
    updateExpiryCountdowns();
    window.setInterval(updateExpiryCountdowns, 60000);

    const sidebar = document.querySelector('.sidebar');
    const main = document.querySelector('.main');

    if (sidebar && main) {
        sidebar.id = 'admin-sidebar';
        const links = Array.from(sidebar.querySelectorAll(':scope > a'));
        const brand = document.createElement('div');
        brand.className = 'sidebar-brand';
        brand.innerHTML = '<span class="sidebar-brand-mark" aria-hidden="true"><svg viewBox="0 0 32 32" fill="none"><path d="M5 8.5 16 3l11 5.5v15L16 29 5 23.5v-15Z" stroke="currentColor" stroke-width="2"/><path d="m10 12 6-3 6 3v8l-6 3-6-3v-8Z" fill="currentColor" opacity=".9"/></svg></span><span><strong>Telebirr</strong><small>ADMIN CONSOLE</small></span>';
        const navigation = document.createElement('nav');
        navigation.className = 'sidebar-nav';
        navigation.setAttribute('aria-label', 'Admin navigation');

        const iconPaths = {
            'Overview': '<path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7h-6v7H4a1 1 0 0 1-1-1V10Z"/>',
            'Users': '<path d="M16 21v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2"/><circle cx="9.5" cy="7" r="4"/><path d="M20 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/>',
            'Subscriptions': '<rect x="3" y="5" width="18" height="15" rx="2"/><path d="M7 9h10M7 13h6M7 17h3"/>',
            'Plans': '<path d="M4 5h16M4 12h16M4 19h16"/><circle cx="8" cy="5" r="2"/><circle cx="16" cy="12" r="2"/><circle cx="10" cy="19" r="2"/>',
            'Payments': '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M3 10h18M7 15h4"/>',
            'Reports': '<path d="M4 19V5M4 19h17"/><path d="m7 15 4-4 3 2 6-7"/>',
            'Change Password': '<rect x="4" y="10" width="16" height="11" rx="2"/><path d="M8 10V7a4 4 0 1 1 8 0v3M12 14v3"/>',
            'Logout': '<path d="M10 17l5-5-5-5M15 12H3"/><path d="M12 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-6"/>'
        };

        links.forEach((link) => {
            const label = link.textContent.trim();
            const icon = document.createElement('span');
            icon.className = 'sidebar-link-icon';
            icon.setAttribute('aria-hidden', 'true');
            icon.innerHTML = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${iconPaths[label] ?? ''}</svg>`;
            link.prepend(icon);
            navigation.append(link);
        });

        sidebar.querySelector('h2')?.remove();
        sidebar.prepend(navigation);
        sidebar.prepend(brand);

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
        const logoutIcon = document.createElement('span');
        logoutIcon.className = 'sidebar-link-icon';
        logoutIcon.setAttribute('aria-hidden', 'true');
        logoutIcon.innerHTML = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">${iconPaths.Logout}</svg>`;
        logoutLink.prepend(logoutIcon);
        const footer = document.createElement('div');
        footer.className = 'sidebar-footer';
        footer.append(logoutLink);
        sidebar.append(footer);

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

    document.querySelectorAll('[data-table-search]').forEach((input) => {
        const table = document.querySelector(input.dataset.tableSearch);
        const body = table?.tBodies[0];
        const rows = body ? Array.from(body.rows).filter((row) => !row.hasAttribute('data-search-empty')) : [];
        const emptyRow = body?.querySelector('[data-search-empty]');
        const count = input.parentElement.querySelector('[data-search-count]');

        if (!body) return;

        const filterRows = () => {
            const query = input.value.trim().toLowerCase();
            let visibleCount = 0;

            rows.forEach((row) => {
                const matches = row.textContent.toLowerCase().includes(query);
                row.hidden = !matches;
                if (matches) {
                    visibleCount += 1;
                    row.cells[0].textContent = String(visibleCount);
                }
            });

            if (emptyRow) emptyRow.hidden = visibleCount > 0;
            if (count) count.textContent = `Showing ${visibleCount} of ${rows.length} subscriptions`;
        };

        input.addEventListener('input', filterRows);
        filterRows();
    });

    document.querySelectorAll('button[data-confirm]').forEach((button) => {
        button.addEventListener('click', (event) => {
            if (!window.confirm(button.dataset.confirm)) event.preventDefault();
        });
    });
};

if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initializeAdminUi, { once: true });
} else {
    initializeAdminUi();
}
