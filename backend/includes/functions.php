<?php

function json_response(array $payload, int $status = 200): void {
    http_response_code($status);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store');
    echo json_encode($payload, JSON_UNESCAPED_UNICODE);
    exit;
}

function json_input(): array {
    $raw = file_get_contents('php://input');
    $data = json_decode($raw ?: '{}', true);
    return is_array($data) ? $data : [];
}

function api_error(string $message, int $status = 400, ?string $code = null): void {
    json_response([
        'success' => false,
        'message' => $message,
        'error' => ['code' => $code, 'message' => $message],
    ], $status);
}

function require_string(array $input, string $key, int $max = 255): string {
    $value = trim((string) ($input[$key] ?? ''));
    if ($value === '') api_error("{$key} is required", 422, 'VALIDATION_ERROR');
    if (strlen($value) > $max) api_error("{$key} is too long", 422, 'VALIDATION_ERROR');
    return $value;
}

function secure_random_string(int $bytes = 32): string {
    return rtrim(strtr(base64_encode(random_bytes($bytes)), '+/', '-_'), '=');
}

function bearer_token(): ?string {
    $header = $_SERVER['HTTP_AUTHORIZATION'] ?? '';
    if (!$header && function_exists('getallheaders')) {
        $headers = getallheaders();
        $header = $headers['Authorization'] ?? $headers['authorization'] ?? '';
    }
    if (preg_match('/^Bearer\s+(.+)$/i', $header, $matches)) return trim($matches[1]);
    return null;
}
