<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_admin(['admin','manager','viewer']);
$pdo = database();
$query = trim((string) ($_GET['q'] ?? ''));
if ($query !== '') {
    $like = '%' . $query . '%';
    $statement = $pdo->prepare('SELECT pm.*, u.full_name, u.phone_number, sp.plan_name FROM payments pm JOIN users u ON u.id=pm.user_id JOIN subscription_plans sp ON sp.id=pm.plan_id WHERE pm.order_reference LIKE ? OR u.full_name LIKE ? OR u.phone_number LIKE ? ORDER BY pm.created_at DESC');
    $statement->execute([$like, $like, $like]);
} else {
    $statement = $pdo->query('SELECT pm.*, u.full_name, u.phone_number, sp.plan_name FROM payments pm JOIN users u ON u.id=pm.user_id JOIN subscription_plans sp ON sp.id=pm.plan_id ORDER BY pm.created_at DESC');
}
$payments = $statement->fetchAll();
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Payments</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
</head>
<body>
    <?php require __DIR__ . '/sidebar.php'; ?>
    <main class="main">
        <header><h1>Payments</h1></header>
        <form class="toolbar">
            <input name="q" value="<?= htmlspecialchars($query) ?>" placeholder="Search reference, name or phone">
            <button type="submit">Search</button>
        </form>
        <div class="table-wrap">
            <table>
                <thead>
                    <tr><th>Reference</th><th>User</th><th>Plan</th><th>Amount</th><th>Status</th><th>Created</th><th>Verified</th></tr>
                </thead>
                <tbody>
                    <?php foreach ($payments as $payment): ?>
                        <tr>
                            <td><?= htmlspecialchars($payment['order_reference']) ?></td>
                            <td><?= htmlspecialchars($payment['full_name']) ?><br><?= htmlspecialchars($payment['phone_number']) ?></td>
                            <td><?= htmlspecialchars($payment['plan_name']) ?></td>
                            <td>ETB <?= number_format((float) $payment['amount'], 2) ?></td>
                            <td><?= htmlspecialchars($payment['payment_status']) ?></td>
                            <td><?= htmlspecialchars($payment['created_at']) ?></td>
                            <td><?= htmlspecialchars($payment['verified_at'] ?: '—') ?></td>
                        </tr>
                    <?php endforeach; ?>
                </tbody>
            </table>
        </div>
    </main>
</body>
</html>
