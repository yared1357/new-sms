<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';

$requestPath = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH) ?: '/';
$isShortLoginUrl = preg_match('~/backend/login/?$~', $requestPath) === 1;
$backendPath = $isShortLoginUrl ? dirname(rtrim($requestPath, '/')) : '';
$stylesheetPath = $isShortLoginUrl ? $backendPath . '/assets/css/admin.css' : '../assets/css/admin.css';
$dashboardPath = $isShortLoginUrl ? $backendPath . '/admin/dashboard.php' : 'dashboard.php';

$error = '';
if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $phoneNumber = trim((string) ($_POST['phone_number'] ?? ''));
    $password = (string) ($_POST['password'] ?? '');
    $statement = database()->prepare('SELECT * FROM admin_users WHERE username = ? LIMIT 1');
    $statement->execute([$phoneNumber]);
    $admin = $statement->fetch();
    if (!$admin || $admin['status'] !== 'active' || !password_verify($password, $admin['password_hash'])) {
        $error = 'Invalid phone number or password.';
    } else {
        session_regenerate_id(true);
        $_SESSION['admin_user'] = [
            'id' => (int) $admin['id'],
            'full_name' => $admin['full_name'],
            'username' => $admin['username'],
            'role' => $admin['role'],
            'status' => $admin['status'],
        ];
        header('Location: ' . $dashboardPath);
        exit;
    }
}
?>
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Admin Login</title><link rel="stylesheet" href="<?= htmlspecialchars($stylesheetPath, ENT_QUOTES, 'UTF-8') ?>"></head>
<body class="login-page"><main class="login-card"><h1>Admin Sign In</h1><?php if ($error): ?><p class="error"><?= htmlspecialchars($error) ?></p><?php endif; ?><form method="post"><label>Phone number<input name="phone_number" type="tel" autocomplete="username" required></label><label>Password<span class="password-field"><input name="password" type="password" autocomplete="current-password" required><button class="password-toggle" type="button" aria-label="Show password" aria-pressed="false"><svg viewBox="0 0 24 24" aria-hidden="true"><path class="eye-open" d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z"/><circle class="eye-open" cx="12" cy="12" r="3"/><path class="eye-slash" d="m3 3 18 18"/><path class="eye-slash" d="M10.6 5.1A11 11 0 0 1 12 5c6.4 0 10 7 10 7a15 15 0 0 1-3.1 3.8M6.2 6.2C3.5 8 2 12 2 12s3.6 7 10 7a10 10 0 0 0 3.5-.6"/></svg></button></span></label><button type="submit">Login</button></form></main></body></html>
