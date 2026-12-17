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
$password = (string) ($input['password'] ?? '');
if ($password === '') api_error('Password is required', 422, 'VALIDATION_ERROR');

$statement = database()->prepare('SELECT *, UNIX_TIMESTAMP(created_at) * 1000 AS created_at_millis FROM users WHERE phone_number = ? LIMIT 1');
$statement->execute([$phone]);
$user = $statement->fetch();

if ($user && $user['account_status'] === 'active') {
    $resetQuery = database()->prepare('SELECT 1 FROM user_password_resets WHERE user_id = ? LIMIT 1');
    $resetQuery->execute([(int) $user['id']]);
    $resetRequired = (bool) $resetQuery->fetchColumn();

    if ($resetRequired) {
        if (preg_match('/^[0-9]{6}$/', $password) && verify_temporary_password(database(), $phone, $password, false)) {
            json_response([
                'success' => true,
                'data' => ['password_change_required' => true],
            ]);
        }
    } elseif (password_verify($password, $user['password_hash'])) {
        json_response([
            'success' => true,
            'data' => [
                'token' => create_user_token((int) $user['id']),
                'user' => public_user($user),
            ],
        ]);
    }
}

api_error('Invalid phone number or password', 401, 'INVALID_CREDENTIALS');
