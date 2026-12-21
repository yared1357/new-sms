<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'GET') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

$user = authenticated_user();
$statement = database()->prepare(
    'SELECT r.id, r.status, r.created_at, p.plan_name, p.duration, p.price
     FROM package_requests r
     JOIN subscription_plans p ON p.id = r.plan_id
     WHERE r.user_id = ?
     ORDER BY r.created_at DESC, r.id DESC
     LIMIT 1'
);
$statement->execute([(int) $user['id']]);
$request = $statement->fetch() ?: null;

if ($request) {
    $request['id'] = (int) $request['id'];
    $request['duration'] = (int) $request['duration'];
}

json_response(['success' => true, 'data' => ['request' => $request]]);