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
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Subscriptions</title><link rel="stylesheet" href="../assets/css/admin.css"></head><body><aside class="sidebar"><h2>System Admin</h2><a href="dashboard.php">Overview</a><a href="users.php">Users</a><a class="active" href="subscriptions.php">Subscriptions</a><a href="plans.php">Plans</a><a href="payments.php">Payments</a><a href="reports.php">Reports</a></aside><main class="main"><header><h1>Subscriptions</h1></header><div class="toolbar"><input type="search" data-table-search="#subscription-table" aria-label="Search subscriptions" placeholder="Search name, phone, plan, or status"><span class="search-count" data-search-count role="status" aria-live="polite"></span></div><div class="table-wrap"><table id="subscription-table"><thead><tr><th>S.N</th><th>Name</th><th>Phone Number</th><th>Plan</th><th>Start</th><th>Expiry</th><th>Status</th><th>Actions</th></tr></thead><tbody><?php foreach ($rows as $index => $row): ?><tr><td><?= $index + 1 ?></td><td><?= htmlspecialchars($row['full_name']) ?></td><td><?= htmlspecialchars($row['phone_number']) ?></td><td><?= htmlspecialchars($row['plan_name']) ?></td><td><?= htmlspecialchars($row['start_date']) ?></td><td><?= htmlspecialchars($row['expiry_date']) ?></td><td><?= htmlspecialchars($row['status']) ?></td><td><form method="post" class="inline-actions"><input type="hidden" name="id" value="<?= (int) $row['id'] ?>"><button name="action" value="activate" data-confirm="Are you sure you want to activate this subscription?">Activate</button><button name="action" value="suspend" data-confirm="Are you sure you want to suspend this subscription?">Suspend</button><button name="action" value="extend" data-confirm="Are you sure you want to extend this subscription by 30 days?">Extend 30d</button></form></td></tr><?php endforeach; ?><tr data-search-empty hidden><td colspan="8">No subscriptions match your search.</td></tr></tbody></table></div></main></body></html>
