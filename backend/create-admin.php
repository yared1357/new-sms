<?php

if (PHP_SAPI !== 'cli') exit('Run this script from the command line.');
require_once __DIR__ . '/config/database.php';

if ($argc < 4) {
    echo "Usage: php create-admin.php <full-name> <phone-number> <password> [role]\n";
    exit(1);
}

$fullName = trim($argv[1]);
$phoneNumber = trim($argv[2]);
$password = $argv[3];
$role = $argv[4] ?? 'admin';
if (!in_array($role, ['super_admin','admin','manager','viewer'], true)) exit("Invalid role\n");
if ($fullName === '' || $phoneNumber === '' || strlen($password) < 4) exit("Name and phone are required; password must contain at least 4 characters\n");

try {
    $statement = database()->prepare(
        'INSERT INTO admin_users (full_name, username, password_hash, role, status)
         VALUES (?, ?, ?, ?, ?)
         ON DUPLICATE KEY UPDATE full_name = VALUES(full_name), password_hash = VALUES(password_hash),
                                 role = VALUES(role), status = VALUES(status)'
    );
    $statement->execute([$fullName, $phoneNumber, password_hash($password, PASSWORD_DEFAULT), $role, 'active']);
    echo "Admin account ready for phone: {$phoneNumber}\n";
} catch (Throwable $exception) {
    echo "Could not create admin: " . $exception->getMessage() . "\n";
    exit(1);
}
