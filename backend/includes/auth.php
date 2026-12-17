<?php

require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/functions.php';

function create_user_token(int $userId): string {
    $token = secure_random_string(48);
    $hash = hash('sha256', $token);
    $expires = (new DateTimeImmutable('+'.TOKEN_TTL_HOURS.' hours'))->format('Y-m-d H:i:s');
    $statement = database()->prepare(
        'INSERT INTO auth_tokens (user_id, token_hash, expires_at) VALUES (?, ?, ?)'
    );
    $statement->execute([$userId, $hash, $expires]);
    return $token;
}

function revoke_user_tokens(int $userId): void {
    $statement = database()->prepare('UPDATE auth_tokens SET revoked_at = NOW() WHERE user_id = ? AND revoked_at IS NULL');
    $statement->execute([$userId]);
}

function revoke_bearer_token(?string $token): void {
    if (!$token) return;
    $statement = database()->prepare(
        'UPDATE auth_tokens SET revoked_at = NOW() WHERE token_hash = ? AND revoked_at IS NULL'
    );
    $statement->execute([hash('sha256', $token)]);
}

function authenticated_user(): array {
    $token = bearer_token();
    if (!$token) api_error('Authentication required', 401, 'UNAUTHORIZED');

    $statement = database()->prepare(
        'SELECT u.*, UNIX_TIMESTAMP(u.created_at) * 1000 AS created_at_millis FROM auth_tokens t
         JOIN users u ON u.id = t.user_id
         WHERE t.token_hash = ? AND t.revoked_at IS NULL AND t.expires_at > NOW()
         LIMIT 1'
    );
    $statement->execute([hash('sha256', $token)]);
    $user = $statement->fetch();
    if (!$user) api_error('Invalid or expired session', 401, 'UNAUTHORIZED');
    if (($user['account_status'] ?? 'suspended') !== 'active') {
        api_error('Account is suspended', 403, 'ACCOUNT_SUSPENDED');
    }
    return $user;
}

function public_user(array $user): array {
    return [
        'id' => (int) $user['id'],
        'full_name' => $user['full_name'],
        'phone_number' => $user['phone_number'],
        'account_status' => $user['account_status'],
        'created_at_millis' => (int) ($user['created_at_millis'] ?? 0),
    ];
}
