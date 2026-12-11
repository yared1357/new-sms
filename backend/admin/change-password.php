<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
$admin = require_admin();
$pdo = database();

if (empty($_SESSION['admin_password_csrf'])) {
    $_SESSION['admin_password_csrf'] = bin2hex(random_bytes(32));
}

$error = '';
$notice = $_SESSION['admin_password_notice'] ?? '';
unset($_SESSION['admin_password_notice']);

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $csrfToken = (string) ($_POST['csrf_token'] ?? '');
    $currentPassword = (string) ($_POST['current_password'] ?? '');
    $newPassword = (string) ($_POST['new_password'] ?? '');
    $confirmPassword = (string) ($_POST['confirm_password'] ?? '');

    if (!hash_equals($_SESSION['admin_password_csrf'], $csrfToken)) {
        $error = 'Your session expired. Please reload the page and try again.';
    } elseif (strlen($newPassword) < 6) {
        $error = 'Your new password must be at least 6 characters long.';
    } elseif ($newPassword !== $confirmPassword) {
        $error = 'The new password and confirmation do not match.';
    } elseif ($currentPassword === $newPassword) {
        $error = 'Your new password must be different from your current password.';
    } else {
        $statement = $pdo->prepare('SELECT password_hash FROM admin_users WHERE id = ? AND status = ?');
        $statement->execute([(int) $admin['id'], 'active']);
        $currentHash = $statement->fetchColumn();

        if ($currentHash === false || !password_verify($currentPassword, $currentHash)) {
            $error = 'The current password is incorrect.';
        } else {
            $statement = $pdo->prepare('UPDATE admin_users SET password_hash = ? WHERE id = ? AND status = ?');
            $statement->execute([password_hash($newPassword, PASSWORD_DEFAULT), (int) $admin['id'], 'active']);
            $_SESSION['admin_password_csrf'] = bin2hex(random_bytes(32));
            $_SESSION['admin_password_notice'] = 'Your password has been changed successfully.';
            header('Location: change-password.php');
            exit;
        }
    }
}
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Change Password</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
    <style>
        .password-card { max-width: 560px; margin: 0 auto; padding: 24px; background: var(--panel); border: 1px solid var(--line); border-radius: 12px; box-shadow: 0 8px 24px #17212b0d; }
        .password-card h2 { margin: 0 0 8px; }
        .password-card > p { margin: 0 0 20px; color: var(--muted); line-height: 1.5; }
        .password-form { display: grid; gap: 16px; }
        .password-form label { display: grid; gap: 7px; color: #2563a6; font-size: 14px; font-weight: 700; }
        .password-form input { width: 100%; padding: 11px 46px 11px 12px; border: 1px solid #d0d5dd; border-radius: 7px; }
        .password-form input:focus { outline: none; border-color: #166b45; box-shadow: 0 0 0 3px #166b4520; }
        .password-form .password-field { display: flex; position: relative; }
        .password-form button { justify-self: start; }
        .password-message { margin: 0 0 16px; padding: 12px 14px; border-radius: 7px; background: #dff3e6; color: #17633a; }
        .password-error { margin: 0 0 16px; padding: 12px 14px; border-radius: 7px; background: #fee4e2; color: #b42318; }
    </style>
</head>
<body>
    <aside class="sidebar">
        <h2>System Admin</h2>
        <a href="dashboard.php">Overview</a>
        <a href="users.php">Users</a>
        <a href="subscriptions.php">Subscriptions</a>
        <a href="plans.php">Plans</a>
        <a href="payments.php">Payments</a>
        <a href="reports.php">Reports</a>
    </aside>
    <main class="main">
        <header><h1>Change Password</h1></header>
        <?php if ($notice !== ''): ?>
            <p class="password-message" role="status"><?= htmlspecialchars($notice, ENT_QUOTES, 'UTF-8') ?></p>
        <?php endif; ?>
        <?php if ($error !== ''): ?>
            <p class="password-error" role="alert"><?= htmlspecialchars($error, ENT_QUOTES, 'UTF-8') ?></p>
        <?php endif; ?>
        <section class="password-card">
            <h2>Update your password</h2>
            <p>Choose a new password with at least 6 characters. You’ll need your current password to confirm this change.</p>
            <form class="password-form" method="post" autocomplete="off">
                <input type="hidden" name="csrf_token" value="<?= htmlspecialchars($_SESSION['admin_password_csrf'], ENT_QUOTES, 'UTF-8') ?>">
                <label>
                    Current password
                    <span class="password-field">
                        <input type="password" name="current_password" autocomplete="current-password" required>
                        <button class="password-toggle" type="button" aria-label="Show current password" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path class="eye-open" d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z"/><circle class="eye-open" cx="12" cy="12" r="3"/><path class="eye-slash" d="m3 3 18 18"/><path class="eye-slash" d="M10.6 5.1A11 11 0 0 1 12 5c6.4 0 10 7 10 7a15 15 0 0 1-3.1 3.8M6.2 6.2C3.5 8 2 12 2 12s3.6 7 10 7a10 10 0 0 0 3.5-.6"/></svg>
                        </button>
                    </span>
                </label>
                <label>
                    New password
                    <span class="password-field">
                        <input type="password" name="new_password" autocomplete="new-password" minlength="6" required>
                        <button class="password-toggle" type="button" aria-label="Show new password" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path class="eye-open" d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z"/><circle class="eye-open" cx="12" cy="12" r="3"/><path class="eye-slash" d="m3 3 18 18"/><path class="eye-slash" d="M10.6 5.1A11 11 0 0 1 12 5c6.4 0 10 7 10 7a15 15 0 0 1-3.1 3.8M6.2 6.2C3.5 8 2 12 2 12s3.6 7 10 7a10 10 0 0 0 3.5-.6"/></svg>
                        </button>
                    </span>
                </label>
                <label>
                    Confirm new password
                    <span class="password-field">
                        <input type="password" name="confirm_password" autocomplete="new-password" minlength="6" required>
                        <button class="password-toggle" type="button" aria-label="Show password confirmation" aria-pressed="false">
                            <svg viewBox="0 0 24 24" aria-hidden="true"><path class="eye-open" d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z"/><circle class="eye-open" cx="12" cy="12" r="3"/><path class="eye-slash" d="m3 3 18 18"/><path class="eye-slash" d="M10.6 5.1A11 11 0 0 1 12 5c6.4 0 10 7 10 7a15 15 0 0 1-3.1 3.8M6.2 6.2C3.5 8 2 12 2 12s3.6 7 10 7a10 10 0 0 0 3.5-.6"/></svg>
                        </button>
                    </span>
                </label>
                <button type="submit">Change Password</button>
            </form>
        </section>
    </main>
</body>
</html>
