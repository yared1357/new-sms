<?php

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Headers: Authorization, Content-Type');
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../includes/functions.php';
require_once __DIR__ . '/../includes/auth.php';

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') exit;
if ($_SERVER['REQUEST_METHOD'] !== 'GET') api_error('Method not allowed', 405, 'METHOD_NOT_ALLOWED');

authenticated_user();
$statement = database()->query(
    'SELECT id, plan_name, duration, price, description, is_active
     FROM subscription_plans WHERE is_active = 1 ORDER BY duration ASC'
);
$plans = $statement->fetchAll();
foreach ($plans as &$plan) {
    $plan['id'] = (int) $plan['id'];
    $plan['duration'] = (int) $plan['duration'];
    $plan['is_active'] = (bool) $plan['is_active'];
}
unset($plan);

json_response(['success' => true, 'data' => ['plans' => $plans]]);
