<?php
require_once __DIR__ . '/../config/database.php';

$currentPage = basename($_SERVER['PHP_SELF'] ?? '');
$pendingPackageRequestCount = (int) database()
    ->query("SELECT COUNT(*) FROM package_requests WHERE status = 'pending'")
    ->fetchColumn();
?>
<aside class="sidebar">
    <h2>System Admin</h2>
    <a class="<?= $currentPage === 'dashboard.php' ? 'active' : '' ?>" href="dashboard.php">Overview</a>
    <a class="<?= $currentPage === 'users.php' ? 'active' : '' ?>" href="users.php">Users</a>
    <a class="<?= $currentPage === 'subscriptions.php' ? 'active' : '' ?>" href="subscriptions.php">Subscriptions</a>
    <a class="package-requests-link <?= $currentPage === 'package-requests.php' ? 'active' : '' ?>" href="package-requests.php">
        <span>Package Requests</span>
        <?php if ($pendingPackageRequestCount > 0): ?>
            <span class="sidebar-badge" aria-label="<?= $pendingPackageRequestCount ?> pending package requests"><?= $pendingPackageRequestCount > 99 ? '99+' : $pendingPackageRequestCount ?></span>
        <?php endif; ?>
    </a>
    <a class="<?= $currentPage === 'plans.php' ? 'active' : '' ?>" href="plans.php">Plans</a>
    <a class="<?= $currentPage === 'payments.php' ? 'active' : '' ?>" href="payments.php">Payments</a>
    <a class="<?= $currentPage === 'reports.php' ? 'active' : '' ?>" href="reports.php">Reports</a>
</aside>