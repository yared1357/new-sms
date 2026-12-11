<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'POST') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$input = json_input();
$phone = require_string($input, 'phone_number', 20);
$password = (string) ($input['password'] ?? '');
if ($password === '') api_error('Password is required', 422, 'VALIDATION_ERROR');

$statement = database()->prepare('SELECT * FROM users WHERE phone_number = ? LIMIT 1');
$statement->execute([$phone]);
$user = $statement->fetch();

if (!$user || !password_verify($password, $user['password_hash'])) {
    api_error('Invalid phone number or password', 401, 'INVALID_CREDENTIALS');
}

json_response([
    'success' => true,
    'data' => [
        'token' => create_user_token((int) $user['id']),
        'user' => public_user($user),
    ],
]);
