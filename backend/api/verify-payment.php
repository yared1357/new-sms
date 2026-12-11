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
$orderReference = require_string($input, 'order_reference', 80);

$pdo = database();
$statement = $pdo->prepare(
    'SELECT pm.*, sp.duration, sp.price
     FROM payments pm JOIN subscription_plans sp ON sp.id = pm.plan_id
     WHERE pm.order_reference = ? AND pm.user_id = ? LIMIT 1'
);
$statement->execute([$orderReference, (int) $user['id']]);
$payment = $statement->fetch();
if (!$payment) api_error('Payment order not found', 404, 'PAYMENT_NOT_FOUND');

try {
    $providerResponse = payment_provider()->verify($payment);
} catch (Throwable $exception) {
    api_error($exception->getMessage(), 503, 'PAYMENT_NOT_CONFIGURED');
}

if (($providerResponse['payment_status'] ?? '') !== 'successful') {
    json_response(['success' => true, 'data' => [
        'payment_status' => 'pending',
        'subscription_status' => null,
    ]]);
}

$pdo->beginTransaction();
try {
    $lock = $pdo->prepare('SELECT payment_status FROM payments WHERE id = ? FOR UPDATE');
    $lock->execute([(int) $payment['id']]);
    $locked = $lock->fetch();

    if (($locked['payment_status'] ?? '') !== 'successful') {
        if ((float) $payment['amount'] !== (float) $payment['price']) {
            throw new RuntimeException('Payment amount does not match the plan price.');
        }

        $update = $pdo->prepare(
            'UPDATE payments SET payment_status = ?, provider_transaction_id = ?, verified_at = NOW() WHERE id = ?'
        );
        $update->execute([
            'successful',
            $providerResponse['provider_transaction_id'] ?? null,
            (int) $payment['id'],
        ]);

        $expireOld = $pdo->prepare(
            "UPDATE subscriptions SET status = 'expired' WHERE user_id = ? AND status = 'active'"
        );
        $expireOld->execute([(int) $user['id']]);

        $durationDays = (int) $payment['duration'];
        $insert = $pdo->prepare(
            'INSERT INTO subscriptions (user_id, plan_id, start_date, expiry_date, status)
             VALUES (?, ?, NOW(), DATE_ADD(NOW(), INTERVAL ? DAY), ?)'
        );
        $insert->execute([(int) $user['id'], (int) $payment['plan_id'], $durationDays, 'active']);
    }

    $pdo->commit();
} catch (Throwable $exception) {
    $pdo->rollBack();
    api_error($exception->getMessage(), 409, 'PAYMENT_VERIFICATION_FAILED');
}

json_response(['success' => true, 'data' => [
    'payment_status' => 'successful',
    'subscription_status' => 'active',
]]);
