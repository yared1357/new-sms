<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
$admin = require_admin();
$pdo = database();
$metrics = [
    'users' => (int) $pdo->query('SELECT COUNT(*) FROM users')->fetchColumn(),
    'active' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions WHERE status='active' AND expiry_date > NOW()")->fetchColumn(),
    'expired' => (int) $pdo->query("SELECT COUNT(*) FROM subscriptions WHERE status='expired' OR expiry_date <= NOW()")->fetchColumn(),
    'pending' => (int) $pdo->query("SELECT COUNT(*) FROM payments WHERE payment_status='pending'")->fetchColumn(),
    'revenue' => (float) $pdo->query("SELECT COALESCE(SUM(amount),0) FROM payments WHERE payment_status='successful'")->fetchColumn(),
];
?>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Dashboard</title><link rel="stylesheet" href="../assets/css/admin.css"></head>
<body><aside class="sidebar"><h2>Telebirr Admin</h2><a class="active" href="dashboard.php">Overview</a><a href="users.php">Users</a><a href="subscriptions.php">Subscriptions</a><a href="plans.php">Plans</a><a href="payments.php">Payments</a><a href="reports.php">Reports</a></aside><main class="main"><header><div><h1>Dashboard</h1><p><?= htmlspecialchars($admin['full_name']) ?> (<?= htmlspecialchars($admin['role']) ?>)</p></div></header><section class="cards"><article><span>Total Registered Users</span><strong><?= $metrics['users'] ?></strong></article><article><span>Active Subscribers</span><strong><?= $metrics['active'] ?></strong></article><article><span>Expired Subscribers</span><strong><?= $metrics['expired'] ?></strong></article><article><span>Pending Payments</span><strong><?= $metrics['pending'] ?></strong></article><article><span>Total Revenue</span><strong>ETB <?= number_format($metrics['revenue'], 2) ?></strong></article></section></main></body></html>
