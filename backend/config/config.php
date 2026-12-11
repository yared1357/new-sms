<?php

const APP_NAME = 'Telebirr Subscription';
const APP_ENV = 'local';
const MOCK_PAYMENTS = true;
const TOKEN_TTL_HOURS = 24 * 30;

function env_value(string $key, ?string $default = null): ?string {
    $value = getenv($key);
    return $value === false ? $default : $value;
}
