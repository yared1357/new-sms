<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_admin(['admin','manager']);
$pdo = database();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);
    $action = $_POST['action'] ?? '';
    if ($id && $action === 'activate') {
        $pdo->prepare("UPDATE subscriptions SET status='active', expiry_date = GREATEST(expiry_date, NOW()) WHERE id=?")->execute([$id]);
    } elseif ($id && $action === 'suspend') {
        $pdo->prepare("UPDATE subscriptions SET status='suspended' WHERE id=?")->execute([$id]);
    } elseif ($id && $action === 'extend') {
        $pdo->prepare("UPDATE subscriptions SET expiry_date = DATE_ADD(GREATEST(expiry_date, NOW()), INTERVAL 30 DAY), status='active' WHERE id=?")->execute([$id]);
    }
    header('Location: subscriptions.php'); exit;
}

$rows = $pdo->query("SELECT s.*, u.full_name, u.phone_number, p.plan_name FROM subscriptions s JOIN users u ON u.id=s.user_id JOIN subscription_plans p ON p.id=s.plan_id ORDER BY s.created_at DESC")->fetchAll();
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
        <header><h1>Subscriptions</h1></header>
        <div class="toolbar">
            <input type="search" data-table-search="#subscription-table" aria-label="Search subscriptions" placeholder="Search name, phone, plan, or status">
            <span class="search-count" data-search-count role="status" aria-live="polite"></span>
        </div>
        <div class="table-wrap">
            <table id="subscription-table">
                <thead>
                    <tr><th>S.N</th><th>Name</th><th>Phone Number</th><th>Plan</th><th>Start</th><th>Expiry</th><th>Status</th><th>Actions</th></tr>
                </thead>
                <tbody>
                    <?php foreach ($rows as $index => $row): ?>
                        <tr>
                            <td><?= $index + 1 ?></td>
                            <td><?= htmlspecialchars($row['full_name']) ?></td>
                            <td><?= htmlspecialchars($row['phone_number']) ?></td>
                            <td><?= htmlspecialchars($row['plan_name']) ?></td>
                            <td><?= htmlspecialchars($row['start_date']) ?></td>
                            <td><?= htmlspecialchars($row['expiry_date']) ?></td>
                            <td><?= htmlspecialchars($row['status']) ?></td>
                            <td>
                                <form method="post" class="inline-actions" data-confirm-form>
                                    <input type="hidden" name="id" value="<?= (int) $row['id'] ?>">
                                    <button name="action" value="activate" data-confirm-title="Activate subscription?" data-confirm-message="Are you sure you want to activate the subscription for <?= htmlspecialchars($row['full_name'], ENT_QUOTES) ?>?">Activate</button>
                                    <button name="action" value="suspend" data-confirm-title="Suspend subscription?" data-confirm-message="Are you sure you want to suspend the subscription for <?= htmlspecialchars($row['full_name'], ENT_QUOTES) ?>?">Suspend</button>
                                    <button name="action" value="extend" data-confirm-title="Extend subscription?" data-confirm-message="Are you sure you want to extend <?= htmlspecialchars($row['full_name'], ENT_QUOTES) ?>’s subscription by 30 days?">Extend 30d</button>
                                </form>
                            </td>
                        </tr>
                    <?php endforeach; ?>
                    <tr data-search-empty hidden><td colspan="8">No subscriptions match your search.</td></tr>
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
                    message.textContent = button.dataset.confirmMessage;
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
