<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/password-reset.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'POST') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$input = json_input();
$phone = require_string($input, 'phone_number', 20);
$code = (string) ($input['temporary_password'] ?? '');
$password = (string) ($input['new_password'] ?? '');
$confirm = (string) ($input['confirm_password'] ?? '');

if (!preg_match('/^[0-9]{6}$/', $code)) api_error('The temporary password is invalid or expired.', 401, 'INVALID_RESET_CODE');
if (strlen($password) < 4) api_error('Password must contain at least 4 characters.', 422, 'VALIDATION_ERROR');
if ($password !== $confirm) api_error('Passwords do not match.', 422, 'VALIDATION_ERROR');
if ($password === $code) api_error('Choose a password different from the temporary password.', 422, 'VALIDATION_ERROR');

$pdo = database();
$pdo->beginTransaction();
try {
    if (!verify_temporary_password($pdo, $phone, $code, true)) {
        $pdo->commit();
        api_error('The temporary password is invalid or expired. Contact the super admin for a new code.', 401, 'INVALID_RESET_CODE');
    }

    $statement = $pdo->prepare('SELECT *, UNIX_TIMESTAMP(created_at) * 1000 AS created_at_millis FROM users WHERE phone_number = ? AND account_status = ? LIMIT 1 FOR UPDATE');
    $statement->execute([$phone, 'active']);
    $user = $statement->fetch();
    if (!$user) {
        $pdo->rollBack();
        api_error('This account is unavailable.', 403, 'ACCOUNT_UNAVAILABLE');
    }

    $newPasswordHash = password_hash($password, PASSWORD_DEFAULT);
    $statement = $pdo->prepare('UPDATE users SET password_hash = ? WHERE id = ?');
    $statement->execute([$newPasswordHash, (int) $user['id']]);
    revoke_user_tokens((int) $user['id']);
    $pdo->commit();
} catch (Throwable $error) {
    if ($pdo->inTransaction()) {
        $pdo->rollBack();
    }
    throw $error;
}

$user['password_hash'] = $newPasswordHash;
json_response([
    'success' => true,
    'data' => [
        'token' => create_user_token((int) $user['id']),
        'user' => public_user($user),
    ],
]);
