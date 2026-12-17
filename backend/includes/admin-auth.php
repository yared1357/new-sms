<?php

require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/functions.php';

if (session_status() !== PHP_SESSION_ACTIVE) {
    session_set_cookie_params([
        'httponly' => true,
        'secure' => (env_value('APP_ENV') === 'production'),
        'samesite' => 'Strict',
    ]);
    session_start();
}

ob_start(static function (string $html): string {
    if (str_contains($html, '<aside class="sidebar">') && !str_contains($html, 'href="change-password.php"')) {
        $html = preg_replace(
            '~(</aside>)~',
            '<a href="change-password.php">Change Password</a>$1',
            $html,
            1
        ) ?? $html;
    }

    if (!preg_match('~<link rel="stylesheet" href="([^"]*admin\.css)"~', $html, $match)) {
        return $html;
    }

    $stylesheetPath = $match[1];
    $uiStylesheetPath = str_replace('admin.css', 'admin-ui.css', $stylesheetPath);
    $scriptPath = preg_replace('~assets/css/admin\.css$~', 'assets/js/admin-ui.js', $stylesheetPath);
    if ($scriptPath === null || $scriptPath === $stylesheetPath) {
        return $html;
    }
    $html = preg_replace(
        '~(<link rel="stylesheet" href=")([^"]*admin\.css)(")~',
        '$1$2?v=' . filemtime(__DIR__ . '/../assets/css/admin.css') . '$3',
        $html,
        1
    ) ?? $html;
    $uiStylesheetPath .= '?v=' . filemtime(__DIR__ . '/../assets/css/admin-ui.css');
    $scriptPath .= '?v=' . filemtime(__DIR__ . '/../assets/js/admin-ui.js');

    $html = str_replace(
        '</head>',
        '<link rel="stylesheet" href="' . htmlspecialchars($uiStylesheetPath, ENT_QUOTES, 'UTF-8') . '"></head>',
        $html
    );
    return str_replace(
        '</body>',
        '<script src="' . htmlspecialchars($scriptPath, ENT_QUOTES, 'UTF-8') . '" defer></script></body>',
        $html
    );
});

function require_admin(array $roles = ['admin', 'manager', 'viewer']): array {
    if (empty($_SESSION['admin_user'])) {
        header('Location: login.php');
        exit;
    }
    $admin = $_SESSION['admin_user'];
    if (($admin['role'] !== 'super_admin' && !in_array($admin['role'], $roles, true)) || $admin['status'] !== 'active') {
        http_response_code(403);
        echo 'Forbidden';
        exit;
    }
    return $admin;
}
