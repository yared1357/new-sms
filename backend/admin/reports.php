<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_admin(['admin','manager','viewer']);
$pdo = database();
$registered = (int) $pdo->query('SELECT COUNT(*) FROM users')->fetchColumn();
$active = (int) $pdo->query("SELECT COUNT(*) FROM subscriptions WHERE status='active' AND expiry_date > NOW()")->fetchColumn();
$expired = (int) $pdo->query("SELECT COUNT(*) FROM subscriptions WHERE status='expired' OR expiry_date <= NOW()")->fetchColumn();
$todayRevenue = (float) $pdo->query("SELECT COALESCE(SUM(amount),0) FROM payments WHERE payment_status='successful' AND DATE(created_at)=CURDATE()")->fetchColumn();
$monthRevenue = (float) $pdo->query("SELECT COALESCE(SUM(amount),0) FROM payments WHERE payment_status='successful' AND DATE_FORMAT(created_at,'%Y-%m')=DATE_FORMAT(NOW(),'%Y-%m')")->fetchColumn();
?>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Reports</title><link rel="stylesheet" href="../assets/css/admin.css"></head><body><aside class="sidebar"><h2>Telebirr Admin</h2><a href="dashboard.php">Overview</a><a href="users.php">Users</a><a href="subscriptions.php">Subscriptions</a><a href="plans.php">Plans</a><a href="payments.php">Payments</a><a class="active" href="reports.php">Reports</a></aside><main class="main"><header><h1>Reports</h1></header><section class="cards"><article><span>Registered Users</span><strong><?= $registered ?></strong></article><article><span>Active Subscribers</span><strong><?= $active ?></strong></article><article><span>Expired Subscribers</span><strong><?= $expired ?></strong></article><article><span>Today's Revenue</span><strong>ETB <?= number_format($todayRevenue,2) ?></strong></article><article><span>Monthly Revenue</span><strong>ETB <?= number_format($monthRevenue,2) ?></strong></article></section></main></body></html>
