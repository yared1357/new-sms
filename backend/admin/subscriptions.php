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
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Subscriptions</title><link rel="stylesheet" href="../assets/css/admin.css"></head><body><aside class="sidebar"><h2>Telebirr Admin</h2><a href="dashboard.php">Overview</a><a href="users.php">Users</a><a class="active" href="subscriptions.php">Subscriptions</a><a href="plans.php">Plans</a><a href="payments.php">Payments</a><a href="reports.php">Reports</a></aside><main class="main"><header><h1>Subscriptions</h1></header><div class="table-wrap"><table><thead><tr><th>User</th><th>Plan</th><th>Start</th><th>Expiry</th><th>Status</th><th>Actions</th></tr></thead><tbody><?php foreach ($rows as $row): ?><tr><td><?= htmlspecialchars($row['full_name']) ?><br><?= htmlspecialchars($row['phone_number']) ?></td><td><?= htmlspecialchars($row['plan_name']) ?></td><td><?= htmlspecialchars($row['start_date']) ?></td><td><?= htmlspecialchars($row['expiry_date']) ?></td><td><?= htmlspecialchars($row['status']) ?></td><td><form method="post" class="inline-actions"><input type="hidden" name="id" value="<?= (int) $row['id'] ?>"><button name="action" value="activate">Activate</button><button name="action" value="suspend">Suspend</button><button name="action" value="extend">Extend 30d</button></form></td></tr><?php endforeach; ?></tbody></table></div></main></body></html>
