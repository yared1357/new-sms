<?php

header('Content-Type: application/json; charset=utf-8');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/payment-service.php';

if ($_SERVER['REQUEST_METHOD'] !== 'POST') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$input = json_input();
$orderReference = trim((string) ($input['order_reference'] ?? $input['orderReference'] ?? $input['orderId'] ?? ''));
if ($orderReference === '') api_error('order_reference is required', 422, 'VALIDATION_ERROR');

$pdo = database();
$statement = $pdo->prepare(
    'SELECT pm.*, sp.duration, sp.price
     FROM payments pm JOIN subscription_plans sp ON sp.id = pm.plan_id
     WHERE pm.order_reference = ? LIMIT 1'
);
$statement->execute([$orderReference]);
$payment = $statement->fetch();
if (!$payment) api_error('Payment order not found', 404, 'PAYMENT_NOT_FOUND');

try {
    $providerResponse = payment_provider()->verify($payment);
} catch (Throwable $exception) {
    api_error('Payment notification could not be verified', 503, 'PAYMENT_VERIFICATION_FAILED');
}

if (($providerResponse['payment_status'] ?? '') !== 'successful') {
    json_response(['success' => true, 'data' => ['payment_status' => 'pending']]);
}

$pdo->beginTransaction();
try {
    $lock = $pdo->prepare('SELECT payment_status FROM payments WHERE id = ? FOR UPDATE');
    $lock->execute([(int) $payment['id']]);
    $locked = $lock->fetch();

    if (($locked['payment_status'] ?? '') !== 'successful') {
        if ((float) $payment['amount'] !== (float) $payment['price']) {
            throw new RuntimeException('Payment amount mismatch.');
        }
        $update = $pdo->prepare(
            'UPDATE payments SET payment_status = ?, provider_transaction_id = ?, verified_at = NOW() WHERE id = ?'
        );
        $update->execute([
            'successful',
            $providerResponse['provider_transaction_id'] ?? null,
            (int) $payment['id'],
        ]);
        $pdo->prepare("UPDATE subscriptions SET status = 'expired' WHERE user_id = ? AND status = 'active'")
            ->execute([(int) $payment['user_id']]);
        $pdo->prepare(
            'INSERT INTO subscriptions (user_id, plan_id, start_date, expiry_date, status)
             VALUES (?, ?, NOW(), DATE_ADD(NOW(), INTERVAL ? DAY), ?)'
        )->execute([(int) $payment['user_id'], (int) $payment['plan_id'], (int) $payment['duration'], 'active']);
    }
    $pdo->commit();
} catch (Throwable $exception) {
    $pdo->rollBack();
    api_error('Payment notification activation failed', 409, 'PAYMENT_VERIFICATION_FAILED');
}

json_response(['success' => true, 'data' => ['payment_status' => 'successful']]);
