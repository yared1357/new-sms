<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_once __DIR__ . '/../includes/subscription-expiry.php';
$admin = require_admin();
$pdo = database();

$latestSubscription = "NOT EXISTS (
    SELECT 1 FROM subscriptions newer
    WHERE newer.user_id = s.user_id
      AND (newer.created_at > s.created_at OR (newer.created_at = s.created_at AND newer.id > s.id))
)";
$metrics = [
    'users' => (int) $pdo->query('SELECT COUNT(*) FROM users')->fetchColumn(),
    'active' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions s WHERE {$latestSubscription} AND s.status='active' AND s.expiry_date > DATE_ADD(NOW(), INTERVAL 7 DAY)")->fetchColumn(),
    'expiring' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions s WHERE {$latestSubscription} AND s.status='active' AND s.expiry_date > NOW() AND s.expiry_date <= DATE_ADD(NOW(), INTERVAL 7 DAY)")->fetchColumn(),
    'expired' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions s WHERE {$latestSubscription} AND s.status <> 'suspended' AND (s.status='expired' OR (s.status='active' AND s.expiry_date <= NOW()))")->fetchColumn(),
    'suspended' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions s WHERE {$latestSubscription} AND s.status='suspended'")->fetchColumn(),
    'pending' => (int) $pdo->query("SELECT COUNT(*) FROM payments WHERE payment_status='pending'")->fetchColumn(),
    'revenue' => (float) $pdo->query("SELECT COALESCE(SUM(amount),0) FROM payments WHERE payment_status='successful'")->fetchColumn(),
];

$watchlistQuery = $pdo->query(
    "SELECT s.id, s.status, s.expiry_date, s.user_id, u.full_name, u.phone_number, p.plan_name,
            UNIX_TIMESTAMP(s.expiry_date) AS expiry_timestamp,
            TIMESTAMPDIFF(SECOND, NOW(), s.expiry_date) AS seconds_remaining
     FROM subscriptions s
     JOIN users u ON u.id = s.user_id
     JOIN subscription_plans p ON p.id = s.plan_id
     WHERE {$latestSubscription}
       AND s.status IN ('active', 'expired')
       AND (s.status = 'expired' OR s.expiry_date <= DATE_ADD(NOW(), INTERVAL 7 DAY))
     ORDER BY (s.status = 'expired' OR s.expiry_date <= NOW()) DESC, s.expiry_date ASC
     LIMIT 30"
);
$watchlist = $watchlistQuery->fetchAll();
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Dashboard</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
</head>
<body>
    <aside class="sidebar">
        <h2>System Admin</h2>
        <a class="active" href="dashboard.php">Overview</a>
        <a href="users.php">Users</a>
        <a href="subscriptions.php">Subscriptions</a>
        <a href="plans.php">Plans</a>
        <a href="payments.php">Payments</a>
        <a href="reports.php">Reports</a>
    </aside>
    <main class="main">
        <header class="dashboard-page-header">
            <div>
                <h1>Dashboard</h1>
                <p>Welcome, <?= htmlspecialchars($admin['full_name']) ?>. Monitor service access and follow up before subscriptions expire.</p>
            </div>
            <span class="admin-role"><?= htmlspecialchars(str_replace('_', ' ', $admin['role'])) ?></span>
        </header>

        <div class="expiry-legend" aria-label="Expiry status color guide">
            <span class="legend-active">Active</span>
            <span class="legend-expiring">Expiring within 7 days</span>
            <span class="legend-expired">Expired</span>
        </div>

        <section class="cards dashboard-expiry-cards" aria-label="Subscription overview">
            <article class="expiry-card card-expiry-active">
                <span>Active · more than 7 days left</span>
                <strong><?= $metrics['active'] ?></strong>
                <a href="subscriptions.php">View subscriptions</a>
            </article>
            <article class="expiry-card card-expiry-expiring">
                <span>Expiring within 7 days</span>
                <strong><?= $metrics['expiring'] ?></strong>
                <a href="#expiry-watchlist">Contact users to renew</a>
            </article>
            <article class="expiry-card card-expiry-expired">
                <span>Expired subscriptions</span>
                <strong><?= $metrics['expired'] ?></strong>
                <a href="#expiry-watchlist">Review expired users</a>
            </article>
            <article class="expiry-card card-expiry-suspended">
                <span>Suspended subscriptions</span>
                <strong><?= $metrics['suspended'] ?></strong>
                <a href="subscriptions.php">Manage subscriptions</a>
            </article>
            <article class="card-users">
                <span>Total Registered Users</span>
                <strong><?= $metrics['users'] ?></strong>
            </article>
            <article class="card-payments">
                <span>Pending Payments</span>
                <strong><?= $metrics['pending'] ?></strong>
            </article>
            <article class="card-revenue">
                <span>Total Revenue</span>
                <strong>ETB <?= number_format($metrics['revenue'], 2) ?></strong>
            </article>
        </section>

        <section class="expiry-watchlist" id="expiry-watchlist">
            <header>
                <div>
                    <h2>Expiry watchlist</h2>
                    <p>Prioritize red accounts first, then reach out to users nearing their deadline.</p>
                </div>
                <a class="watchlist-all-link" href="subscriptions.php">Manage all subscriptions</a>
            </header>
            <div class="table-wrap">
                <table>
                    <thead>
                        <tr>
                            <th>Name</th>
                            <th>Phone</th>
                            <th>Plan</th>
                            <th>Expiry</th>
                            <th>Status</th>
                            <th>Follow-up</th>
                        </tr>
                    </thead>
                    <tbody>
                        <?php foreach ($watchlist as $row): ?>
                            <?php
                            $secondsRemaining = (int) $row['seconds_remaining'];
                            $expiryState = subscription_expiry_state($row['status'], $secondsRemaining);
                            $contactMessage = "Hello {$row['full_name']}, your {$row['plan_name']} subscription has "
                                . ($expiryState['class'] === 'expired' ? 'expired' : 'almost expired')
                                . '. Please contact us to renew your service.';
                            ?>
                            <tr>
                                <td><?= htmlspecialchars($row['full_name']) ?></td>
                                <td><?= htmlspecialchars($row['phone_number']) ?></td>
                                <td><?= htmlspecialchars($row['plan_name']) ?></td>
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
                                    <div class="expiry-actions">
                                        <a href="sms:<?= rawurlencode($row['phone_number']) ?>?body=<?= rawurlencode($contactMessage) ?>">Message</a>
                                        <a href="users.php?q=<?= rawurlencode($row['phone_number']) ?>">Manage user</a>
                                    </div>
                                </td>
                            </tr>
                        <?php endforeach; ?>
                        <?php if (!$watchlist): ?>
                            <tr><td colspan="6">No subscriptions are expired or expiring within the next seven days.</td></tr>
                        <?php endif; ?>
                    </tbody>
                </table>
            </div>
            <p class="expiry-note">The dashboard highlights expiration; it does not automatically suspend accounts. Use Manage user to suspend access, or Message to contact the user.</p>
        </section>
    </main>
</body>
</html>
