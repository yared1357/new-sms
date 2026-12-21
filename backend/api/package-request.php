<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'POST') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$user = authenticated_user();
$input = json_input();
$planId = filter_var($input['plan_id'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
if (!$planId) api_error('A valid package is required', 422, 'VALIDATION_ERROR');

$pdo = database();
$plan = $pdo->prepare('SELECT id FROM subscription_plans WHERE id = ? AND is_active = 1 AND duration > 0');
$plan->execute([$planId]);
if (!$plan->fetch()) api_error('That package is not available', 404, 'PLAN_NOT_FOUND');

$request = $pdo->prepare(
    'INSERT INTO package_requests (user_id, plan_id, status) VALUES (?, ?, \'pending\')'
);
$request->execute([(int) $user['id'], $planId]);

json_response([
    'success' => true,
    'data' => ['request_id' => (int) $pdo->lastInsertId(), 'status' => 'pending'],
], 201);