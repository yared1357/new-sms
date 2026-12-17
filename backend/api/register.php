<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'POST') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$input = json_input();
$fullName = require_string($input, 'full_name', 120);
$phone = require_string($input, 'phone_number', 20);
$password = (string) ($input['password'] ?? '');
$confirm = (string) ($input['confirm_password'] ?? '');

if (!preg_match('/^\+?[0-9]{9,15}$/', $phone)) api_error('Enter a valid phone number', 422, 'VALIDATION_ERROR');
if (strlen($password) < 4) api_error('Password must contain at least 4 characters', 422, 'VALIDATION_ERROR');
if ($password !== $confirm) api_error('Passwords do not match', 422, 'VALIDATION_ERROR');
if (($input['accepted_terms'] ?? false) !== true) api_error('You must accept the Terms and Conditions', 422, 'VALIDATION_ERROR');

try {
    $pdo = database();
    $check = $pdo->prepare('SELECT id FROM users WHERE phone_number = ? LIMIT 1');
    $check->execute([$phone]);
    if ($check->fetch()) api_error('Phone number is already registered', 409, 'PHONE_EXISTS');

    $insert = $pdo->prepare(
        'INSERT INTO users (full_name, phone_number, password_hash, account_status) VALUES (?, ?, ?, ?)'
    );
    $insert->execute([$fullName, $phone, password_hash($password, PASSWORD_DEFAULT), 'active']);
    $userId = (int) $pdo->lastInsertId();

    $select = $pdo->prepare('SELECT *, UNIX_TIMESTAMP(created_at) * 1000 AS created_at_millis FROM users WHERE id = ?');
    $select->execute([$userId]);
    $user = $select->fetch();

    json_response([
        'success' => true,
        'data' => [
            'token' => create_user_token($userId),
            'user' => public_user($user),
        ],
    ], 201);
} catch (PDOException $exception) {
    api_error('Registration could not be completed', 500, 'SERVER_ERROR');
}
