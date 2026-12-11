<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
$admin = require_admin(['admin','manager']);
$pdo = database();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);
    $status = ($_POST['status'] ?? '') === 'active' ? 'active' : 'suspended';
    if ($id) {
        $statement = $pdo->prepare('UPDATE users SET account_status = ? WHERE id = ?');
        $statement->execute([$status, $id]);
    }
    header('Location: users.php'); exit;
}

$query = trim((string) ($_GET['q'] ?? ''));
if ($query !== '') {
    $like = '%' . $query . '%';
    $statement = $pdo->prepare('SELECT * FROM users WHERE full_name LIKE ? OR phone_number LIKE ? ORDER BY created_at DESC');
    $statement->execute([$like, $like]);
} else {
    $statement = $pdo->query('SELECT * FROM users ORDER BY created_at DESC');
}
$users = $statement->fetchAll();
?>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Users</title><link rel="stylesheet" href="../assets/css/admin.css"></head><body><aside class="sidebar"><h2>Telebirr Admin</h2><a href="dashboard.php">Overview</a><a class="active" href="users.php">Users</a><a href="subscriptions.php">Subscriptions</a><a href="plans.php">Plans</a><a href="payments.php">Payments</a><a href="reports.php">Reports</a></aside><main class="main"><header><h1>Registered Users</h1></header><form class="toolbar"><input name="q" value="<?= htmlspecialchars($query) ?>" placeholder="Search name or phone"><button type="submit">Search</button></form><div class="table-wrap"><table><thead><tr><th>Name</th><th>Phone</th><th>Status</th><th>Created</th><th>Action</th></tr></thead><tbody><?php foreach ($users as $user): ?><tr><td><?= htmlspecialchars($user['full_name']) ?></td><td><?= htmlspecialchars($user['phone_number']) ?></td><td><span class="badge <?= $user['account_status'] ?>"><?= htmlspecialchars($user['account_status']) ?></span></td><td><?= htmlspecialchars($user['created_at']) ?></td><td><form method="post"><input type="hidden" name="id" value="<?= (int) $user['id'] ?>"><input type="hidden" name="status" value="<?= $user['account_status'] === 'active' ? 'suspended' : 'active' ?>"><button type="submit"><?= $user['account_status'] === 'active' ? 'Suspend' : 'Activate' ?></button></form></td></tr><?php endforeach; ?></tbody></table></div></main></body></html>
