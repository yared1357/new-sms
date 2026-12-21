<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_admin(['admin', 'manager']);

$pdo = database();
$message = null;

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $requestId = filter_var($_POST['request_id'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
    if (!$requestId || ($_POST['action'] ?? '') !== 'approve') {
        $message = 'Invalid request action.';
    } else {
        try {
            $pdo->beginTransaction();
            $statement = $pdo->prepare(
                'SELECT r.user_id, r.plan_id, r.status, p.duration, p.is_active
                 FROM package_requests r
                 JOIN subscription_plans p ON p.id = r.plan_id
                 WHERE r.id = ? FOR UPDATE'
            );
            $statement->execute([$requestId]);
            $request = $statement->fetch();

            if (!$request || $request['status'] !== 'pending') {
                $pdo->rollBack();
                $message = 'This request is no longer pending.';
            } elseif (!(bool) $request['is_active'] || (int) $request['duration'] < 1) {
                $pdo->rollBack();
                $message = 'The requested package is inactive and cannot be approved.';
            } else {
                $pdo->prepare(
                    "UPDATE subscriptions SET status = 'expired' WHERE user_id = ? AND status = 'active'"
                )->execute([(int) $request['user_id']]);
                $pdo->prepare(
                    "INSERT INTO subscriptions (user_id, plan_id, start_date, expiry_date, status)
                     VALUES (?, ?, NOW(), DATE_ADD(NOW(), INTERVAL ? DAY), 'active')"
                )->execute([
                    (int) $request['user_id'],
                    (int) $request['plan_id'],
                    (int) $request['duration'],
                ]);
                $pdo->prepare(
                    "UPDATE package_requests SET status = 'approved' WHERE id = ? AND status = 'pending'"
                )->execute([$requestId]);
                $pdo->commit();
                $message = 'Request approved and subscription activated.';
            }
        } catch (Throwable $exception) {
            if ($pdo->inTransaction()) $pdo->rollBack();
            $message = 'The request could not be approved. Please try again.';
        }
    }
}

$requests = $pdo->query(
    'SELECT r.id, r.status, r.created_at, u.full_name, u.phone_number,
            p.plan_name, p.duration, p.price
     FROM package_requests r
     JOIN users u ON u.id = r.user_id
     JOIN subscription_plans p ON p.id = r.plan_id
     ORDER BY r.created_at DESC, r.id DESC'
)->fetchAll();
$pendingCount = count(array_filter($requests, static fn(array $request): bool => $request['status'] === 'pending'));
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Package Requests</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
</head>
<body>
    <?php require __DIR__ . '/sidebar.php'; ?>
    <main class="main">
        <header class="subscription-page-header">
            <div>
                <h1>Package Requests</h1>
                <p>Review package choices submitted by users.</p>
            </div>
            <span class="subscription-total"><?= $pendingCount ?> pending</span>
        </header>
        <?php if ($message !== null): ?>
            <p role="status"><?= htmlspecialchars($message) ?></p>
        <?php endif; ?>
        <div class="table-wrap">
            <table>
                <thead>
                    <tr><th>S.N</th><th>Name</th><th>Phone Number</th><th>Package</th><th>Duration</th><th>Price</th><th>Requested</th><th>Status</th><th>Actions</th></tr>
                </thead>
                <tbody>
                    <?php foreach ($requests as $index => $request): ?>
                        <tr>
                            <td><?= $index + 1 ?></td>
                            <td><?= htmlspecialchars($request['full_name']) ?></td>
                            <td><?= htmlspecialchars($request['phone_number']) ?></td>
                            <td><?= htmlspecialchars($request['plan_name']) ?></td>
                            <td><?= (int) $request['duration'] ?> <?= (int) $request['duration'] === 1 ? 'day' : 'days' ?></td>
                            <td>ETB <?= htmlspecialchars($request['price']) ?></td>
                            <td><?= htmlspecialchars($request['created_at']) ?></td>
                            <td><?= htmlspecialchars(ucfirst($request['status'])) ?></td>
                            <td>
                                <?php if ($request['status'] === 'pending'): ?>
                                    <form method="post" onsubmit="return confirm('Approve this request and activate the package for this user?');">
                                        <input type="hidden" name="request_id" value="<?= (int) $request['id'] ?>">
                                        <input type="hidden" name="action" value="approve">
                                        <button type="submit">Approve &amp; activate</button>
                                    </form>
                                <?php else: ?>
                                    &mdash;
                                <?php endif; ?>
                            </td>
                        </tr>
                    <?php endforeach; ?>
                    <?php if (!$requests): ?>
                        <tr><td colspan="9">No package requests yet.</td></tr>
                    <?php endif; ?>
                </tbody>
            </table>
        </div>
    </main>
</body>
</html>