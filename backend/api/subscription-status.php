<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'GET') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$user = authenticated_user();
$pdo = database();

$statement = $pdo->prepare(
    'SELECT s.*, p.plan_name, p.duration, p.price,
            UNIX_TIMESTAMP(s.expiry_date) * 1000 AS expiry_at_millis
     FROM subscriptions s
     JOIN subscription_plans p ON p.id = s.plan_id
     WHERE s.user_id = ?
     ORDER BY s.created_at DESC, s.id DESC LIMIT 1'
);
$statement->execute([(int) $user['id']]);
$subscription = $statement->fetch();

if (!$subscription) {
    json_response([
        'success' => true,
        'data' => [
            'status' => 'none',
            'subscription' => null,
            'created_at_millis' => (int) $user['created_at_millis'],
        ],
    ]);
}

if ($subscription['status'] === 'active' && $subscription['expiry_date'] <= date('Y-m-d H:i:s')) {
    $update = $pdo->prepare("UPDATE subscriptions SET status = 'expired' WHERE id = ?");
    $update->execute([(int) $subscription['id']]);
    $subscription['status'] = 'expired';
}

json_response([
    'success' => true,
    'data' => [
        'status' => $subscription['status'],
        'created_at_millis' => (int) $user['created_at_millis'],
        'subscription' => [
            'id' => (int) $subscription['id'],
            'plan_name' => $subscription['plan_name'],
            'start_date' => $subscription['start_date'],
            'expiry_date' => $subscription['expiry_date'],
            'status' => $subscription['status'],
            'expiry_at_millis' => (int) $subscription['expiry_at_millis'],
            'duration' => (int) $subscription['duration'],
            'price' => (string) $subscription['price'],
        ],
    ],
]);
