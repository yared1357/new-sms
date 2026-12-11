<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';
require_once __DIR__ . '/../includes/payment-service.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'POST') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$user = authenticated_user();
$input = json_input();
$planId = filter_var($input['plan_id'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
if (!$planId) api_error('A valid subscription plan is required', 422, 'VALIDATION_ERROR');

$pdo = database();
$planStatement = $pdo->prepare('SELECT * FROM subscription_plans WHERE id = ? AND is_active = 1');
$planStatement->execute([$planId]);
$plan = $planStatement->fetch();
if (!$plan) api_error('Subscription plan is unavailable', 404, 'PLAN_NOT_FOUND');

$orderReference = 'TB-' . strtoupper(secure_random_string(18));
$insert = $pdo->prepare(
    'INSERT INTO payments (user_id, plan_id, order_reference, amount, payment_method, payment_status)
     VALUES (?, ?, ?, ?, ?, ?)'
);
$insert->execute([
    (int) $user['id'],
    (int) $plan['id'],
    $orderReference,
    $plan['price'],
    env_value('PAYMENT_MODE', 'mock'),
    'pending',
]);

$payment = [
    'id' => (int) $pdo->lastInsertId(),
    'order_reference' => $orderReference,
    'amount' => $plan['price'],
];

try {
    $providerResponse = payment_provider()->create($payment, $plan);
    json_response([
        'success' => true,
        'data' => array_merge($payment, [
            'payment_method' => env_value('PAYMENT_MODE', 'mock'),
            'payment_status' => 'pending',
            'mock' => (bool) ($providerResponse['mock'] ?? false),
            'action_url' => $providerResponse['action_url'] ?? null,
            'action_method' => $providerResponse['action_method'] ?? null,
        ]),
    ], 201);
} catch (Throwable $exception) {
    api_error($exception->getMessage(), 503, 'PAYMENT_NOT_CONFIGURED');
}
