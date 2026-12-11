<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_admin(['admin','manager']);
$pdo = database();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $action = $_POST['action'] ?? '';
    if ($action === 'save') {
        $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);
        $name = trim((string) ($_POST['plan_name'] ?? ''));
        $duration = filter_var($_POST['duration'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
        $price = filter_var($_POST['price'] ?? null, FILTER_VALIDATE_FLOAT);
        $description = trim((string) ($_POST['description'] ?? ''));
        if ($name && $duration && $price !== false) {
            if ($id) {
                $pdo->prepare('UPDATE subscription_plans SET plan_name=?, duration=?, price=?, description=? WHERE id=?')->execute([$name, $duration, $price, $description ?: null, $id]);
            } else {
                $pdo->prepare('INSERT INTO subscription_plans (plan_name,duration,price,description,is_active) VALUES (?,?,?,?,1)')->execute([$name, $duration, $price, $description ?: null]);
            }
        }
    } elseif ($action === 'toggle') {
        $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);
        if ($id) $pdo->prepare('UPDATE subscription_plans SET is_active = NOT is_active WHERE id=?')->execute([$id]);
    }
    header('Location: plans.php'); exit;
}
$plans = $pdo->query('SELECT * FROM subscription_plans ORDER BY duration ASC')->fetchAll();
?>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Plans</title><link rel="stylesheet" href="../assets/css/admin.css"></head><body><aside class="sidebar"><h2>Telebirr Admin</h2><a href="dashboard.php">Overview</a><a href="users.php">Users</a><a href="subscriptions.php">Subscriptions</a><a class="active" href="plans.php">Plans</a><a href="payments.php">Payments</a><a href="reports.php">Reports</a></aside><main class="main"><header><h1>Subscription Plans</h1></header><form class="plan-form" method="post"><input type="hidden" name="action" value="save"><input name="plan_name" placeholder="Plan name" required><input name="duration" type="number" min="1" placeholder="Duration (days)" required><input name="price" type="number" min="0" step="0.01" placeholder="Price (ETB)" required><input name="description" placeholder="Description"><button type="submit">Create Plan</button></form><div class="table-wrap"><table><thead><tr><th>Name</th><th>Duration</th><th>Price</th><th>Active</th><th>Action</th></tr></thead><tbody><?php foreach ($plans as $plan): ?><tr><td><?= htmlspecialchars($plan['plan_name']) ?></td><td><?= (int) $plan['duration'] ?> days</td><td>ETB <?= number_format((float) $plan['price'],2) ?></td><td><?= $plan['is_active'] ? 'Enabled' : 'Disabled' ?></td><td><form method="post"><input type="hidden" name="action" value="toggle"><input type="hidden" name="id" value="<?= (int) $plan['id'] ?>"><button type="submit"><?= $plan['is_active'] ? 'Disable' : 'Enable' ?></button></form></td></tr><?php endforeach; ?></tbody></table></div></main></body></html>
