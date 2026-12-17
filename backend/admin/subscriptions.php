<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_once __DIR__ . '/../includes/subscription-expiry.php';
require_admin(['admin','manager']);
$pdo = database();
$extensionPlans = $pdo->query(
    'SELECT id, plan_name, duration
     FROM subscription_plans
     WHERE is_active = 1 AND duration > 0
     ORDER BY duration ASC, plan_name ASC'
)->fetchAll();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);
    $action = $_POST['action'] ?? '';
    $planId = filter_var($_POST['extension_plan_id'] ?? null, FILTER_VALIDATE_INT);
    if ($id && $action === 'extend' && $planId) {
        $planQuery = $pdo->prepare(
            'SELECT duration FROM subscription_plans WHERE id = ? AND is_active = 1 AND duration > 0'
        );
        $planQuery->execute([$planId]);
        $duration = $planQuery->fetchColumn();
        if ($duration !== false) {
            $duration = (int) $duration;
            $pdo->prepare(
                "UPDATE subscriptions
                 SET expiry_date = DATE_ADD(GREATEST(expiry_date, NOW()), INTERVAL {$duration} DAY), status='active'
                 WHERE id=?"
            )->execute([$id]);
        }
    }
    header('Location: subscriptions.php'); exit;
}

$rows = $pdo->query(
    "SELECT s.*, u.full_name, u.phone_number, p.plan_name,
            UNIX_TIMESTAMP(s.expiry_date) AS expiry_timestamp,
            TIMESTAMPDIFF(SECOND, NOW(), s.expiry_date) AS seconds_remaining
     FROM subscriptions s
     JOIN users u ON u.id=s.user_id
     JOIN subscription_plans p ON p.id=s.plan_id
     ORDER BY s.created_at DESC"
)->fetchAll();
$totalRows = count($rows);
$searchQuery = trim((string) ($_GET['q'] ?? ''));
$selectedFilter = (string) ($_GET['status'] ?? 'all');
$allowedFilters = ['all', 'active', 'expiring', 'expired', 'suspended', 'pending'];
if (!in_array($selectedFilter, $allowedFilters, true)) {
    $selectedFilter = 'all';
}
$normalizedSearch = strtolower($searchQuery);
$rows = array_values(array_filter($rows, static function (array $row) use ($selectedFilter, $normalizedSearch): bool {
    $secondsRemaining = (int) $row['seconds_remaining'];
    $expiryState = subscription_expiry_state($row['status'], $secondsRemaining);
    $matchesFilter = $selectedFilter === 'all' || $expiryState['class'] === $selectedFilter;
    if (!$matchesFilter) {
        return false;
    }

    if ($normalizedSearch === '') {
        return true;
    }

    $searchable = strtolower(implode(' ', [
        $row['full_name'],
        $row['phone_number'],
        $row['plan_name'],
        $row['status'],
        $expiryState['label'],
    ]));
    return str_contains($searchable, $normalizedSearch);
}));
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Subscriptions</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
    <style>
        .subscription-confirm { width: min(440px, calc(100% - 32px)); padding: 0; border: 0; border-radius: 12px; color: var(--text); box-shadow: 0 24px 64px #10182840; }
        .subscription-confirm::backdrop { background: #10182880; backdrop-filter: blur(2px); }
        .subscription-confirm-content { padding: 24px; }
        .subscription-confirm-content h2 { margin: 0 0 8px; font-size: 20px; }
        .subscription-confirm-content p { margin: 0; color: var(--muted); line-height: 1.5; }
        .subscription-confirm-actions { display: flex; justify-content: center; gap: 10px; margin-top: 24px; }
        .subscription-confirm-cancel { padding: 9px 13px; border: 1px solid var(--line); background: #fff; color: var(--text); }
        .subscription-confirm-proceed.danger { background: #b42318; }
    </style>
</head>
<body>
    <aside class="sidebar">
        <h2>System Admin</h2>
        <a href="dashboard.php">Overview</a>
        <a href="users.php">Users</a>
        <a class="active" href="subscriptions.php">Subscriptions</a>
        <a href="plans.php">Plans</a>
        <a href="payments.php">Payments</a>
        <a href="reports.php">Reports</a>
    </aside>
    <main class="main">
        <header class="subscription-page-header">
            <div>
                <h1>Subscriptions</h1>
                <p>Track each service deadline and manage access from one place.</p>
            </div>
            <span class="subscription-total"><?= $totalRows ?> total</span>
        </header>
        <form class="subscription-toolbar" method="get" action="subscriptions.php" data-current-status="<?= htmlspecialchars($selectedFilter) ?>">
            <label class="subscription-search">
                <span>Search subscriptions</span>
                <input type="search" name="q" value="<?= htmlspecialchars($searchQuery) ?>" placeholder="Name, phone, plan, or status">
            </label>
            <label class="subscription-filter">
                <span>Expiry status</span>
                <select id="subscription-expiry-filter" name="status" aria-label="Filter subscriptions by expiry status">
                    <option value="all" <?= $selectedFilter === 'all' ? 'selected' : '' ?>>All statuses</option>
                    <option value="active" <?= $selectedFilter === 'active' ? 'selected' : '' ?>>Active · more than 7 days</option>
                    <option value="expiring" <?= $selectedFilter === 'expiring' ? 'selected' : '' ?>>Near expiry · within 7 days</option>
                    <option value="expired" <?= $selectedFilter === 'expired' ? 'selected' : '' ?>>Expired</option>
                    <option value="suspended" <?= $selectedFilter === 'suspended' ? 'selected' : '' ?>>Suspended</option>
                    <option value="pending" <?= $selectedFilter === 'pending' ? 'selected' : '' ?>>Pending</option>
                </select>
            </label>
            <button type="submit" class="subscription-filter-button">Apply filters</button>
            <?php if ($searchQuery !== '' || $selectedFilter !== 'all'): ?>
                <a class="subscription-clear-filters" href="subscriptions.php">Clear filters</a>
            <?php endif; ?>
            <span class="subscription-results" role="status" aria-live="polite">
                Showing <?= count($rows) ?> of <?= $totalRows ?>
            </span>
        </form>
        <div class="table-wrap">
            <table id="subscription-table">
                <thead>
                    <tr><th>S.N</th><th>Name</th><th>Phone Number</th><th>Plan</th><th>Start</th><th>Expiry</th><th>Status / Time Left</th><th>Actions</th></tr>
                </thead>
                <tbody>
                    <?php foreach ($rows as $index => $row): ?>
                        <?php
                        $secondsRemaining = (int) $row['seconds_remaining'];
                        $expiryState = subscription_expiry_state($row['status'], $secondsRemaining);
                        ?>
                        <tr data-expiry-filter="<?= htmlspecialchars($expiryState['class']) ?>">
                            <td><?= $index + 1 ?></td>
                            <td><?= htmlspecialchars($row['full_name']) ?></td>
                            <td><?= htmlspecialchars($row['phone_number']) ?></td>
                            <td><?= htmlspecialchars($row['plan_name']) ?></td>
                            <td><?= htmlspecialchars($row['start_date']) ?></td>
                            <td><?= htmlspecialchars($row['expiry_date']) ?></td>
                            <td>
                                <span
                                    class="expiry-badge expiry-<?= htmlspecialchars($expiryState['class']) ?>"
                                    data-expiry-badge
                                    data-subscription-status="<?= htmlspecialchars($row['status']) ?>"
                                    data-expiry-until="<?= (int) $row['expiry_timestamp'] ?>"
                                >
                                    <span data-expiry-label><?= htmlspecialchars($expiryState['label']) ?></span>
                                    <span data-expiry-countdown><?= htmlspecialchars(format_subscription_countdown($row['status'], $secondsRemaining)) ?></span>
                                </span>
                            </td>
                            <td>
                                <form method="post" class="inline-actions" data-confirm-form>
                                    <input type="hidden" name="id" value="<?= (int) $row['id'] ?>">
                                    <?php if ($extensionPlans): ?>
                                        <select name="extension_plan_id" aria-label="Extension duration for <?= htmlspecialchars($row['full_name'], ENT_QUOTES) ?>">
                                            <?php foreach ($extensionPlans as $extensionPlan): ?>
                                                <option value="<?= (int) $extensionPlan['id'] ?>" data-duration="<?= (int) $extensionPlan['duration'] ?>" data-plan-name="<?= htmlspecialchars($extensionPlan['plan_name'], ENT_QUOTES) ?>">
                                                    <?= htmlspecialchars($extensionPlan['plan_name']) ?> (<?= (int) $extensionPlan['duration'] ?> <?= (int) $extensionPlan['duration'] === 1 ? 'day' : 'days' ?>)
                                                </option>
                                            <?php endforeach; ?>
                                        </select>
                                        <button name="action" value="extend"
                                            data-confirm-title="Extend subscription?"
                                            data-confirm-message="Extend <?= htmlspecialchars($row['full_name'], ENT_QUOTES) ?>’s subscription using the selected plan duration?">Extend</button>
                                    <?php else: ?>
                                        <span class="no-extension-plans">No active plans</span>
                                    <?php endif; ?>
                                </form>
                            </td>
                        </tr>
                    <?php endforeach; ?>
                    <tr data-subscription-empty <?= $rows ? 'hidden' : '' ?>><td class="subscription-empty" colspan="8">No subscriptions match these filters. Try another status or clear the search.</td></tr>
                </tbody>
            </table>
        </div>
    </main>
    <dialog class="subscription-confirm" id="subscription-confirm" aria-labelledby="subscription-confirm-title" aria-describedby="subscription-confirm-message">
        <div class="subscription-confirm-content">
            <h2 id="subscription-confirm-title">Confirm action</h2>
            <p id="subscription-confirm-message"></p>
            <div class="subscription-confirm-actions">
                <button class="subscription-confirm-cancel" type="button" data-confirm-cancel>Cancel</button>
                <button class="subscription-confirm-proceed" type="button" data-confirm-proceed>Proceed</button>
            </div>
        </div>
    </dialog>
    <script>
        document.getElementById('subscription-expiry-filter')?.addEventListener('change', (event) => {
            event.currentTarget.form.requestSubmit();
        });
    </script>
    <script>
        (() => {
            const dialog = document.getElementById('subscription-confirm');
            const title = document.getElementById('subscription-confirm-title');
            const message = document.getElementById('subscription-confirm-message');
            const cancel = dialog.querySelector('[data-confirm-cancel]');
            const proceed = dialog.querySelector('[data-confirm-proceed]');
            let pendingForm = null;
            let pendingButton = null;

            document.querySelectorAll('form[data-confirm-form]').forEach((form) => {
                form.addEventListener('submit', (event) => {
                    if (form.dataset.confirmed === 'true') {
                        delete form.dataset.confirmed;
                        return;
                    }

                    const button = event.submitter instanceof HTMLButtonElement
                        ? event.submitter
                        : form.querySelector('button[name="action"]');
                    if (!button?.dataset.confirmTitle) return;

                    event.preventDefault();
                    pendingForm = form;
                    pendingButton = button;
                    title.textContent = button.dataset.confirmTitle;
                    const selectedPlan = form.querySelector('[name="extension_plan_id"]')?.selectedOptions[0];
                    if (button.value === 'extend' && selectedPlan) {
                        const duration = Number(selectedPlan.dataset.duration);
                        const durationLabel = `${duration} ${duration === 1 ? 'day' : 'days'}`;
                        message.textContent = `Extend this subscription by ${durationLabel} using ${selectedPlan.dataset.planName}?`;
                    } else {
                        message.textContent = button.dataset.confirmMessage;
                    }
                    proceed.classList.toggle('danger', button.value === 'suspend');
                    dialog.showModal();
                });
            });

            cancel.addEventListener('click', () => dialog.close());
            dialog.addEventListener('close', () => {
                pendingForm = null;
                pendingButton = null;
                proceed.classList.remove('danger');
            });
            proceed.addEventListener('click', () => {
                if (!pendingForm || !pendingButton) return;
                const form = pendingForm;
                const button = pendingButton;
                pendingForm = null;
                pendingButton = null;
                form.dataset.confirmed = 'true';
                dialog.close();
                form.requestSubmit(button);
            });
        })();
    </script>
</body>
</html>
