<?php

require_once __DIR__ . '/../config/config.php';

interface PaymentProvider {
    public function create(array $payment, array $plan): array;
    public function verify(array $payment): array;
}

class MockPaymentProvider implements PaymentProvider {
    public function create(array $payment, array $plan): array {
        if (!MOCK_PAYMENTS || APP_ENV !== 'local') {
            throw new RuntimeException('Mock payments are disabled outside local development.');
        }
        return [
            'mock' => true,
            'payment_status' => 'pending',
            'action_url' => null,
            'action_method' => null,
            'provider_transaction_id' => null,
        ];
    }

    public function verify(array $payment): array {
        if (!MOCK_PAYMENTS || APP_ENV !== 'local') {
            throw new RuntimeException('Mock payments are disabled outside local development.');
        }
        return [
            'mock' => true,
            'payment_status' => 'successful',
            'provider_transaction_id' => 'MOCK-' . $payment['order_reference'],
        ];
    }
}

class OfficialPaymentProvider implements PaymentProvider {
    public function create(array $payment, array $plan): array {
        if (!env_value('TELEBIRR_MERCHANT_APP_ID') || !env_value('TELEBIRR_MERCHANT_API_KEY')) {
            throw new RuntimeException('Official Telebirr merchant credentials are not configured.');
        }
        throw new RuntimeException('Official Telebirr API implementation is intentionally pending merchant documentation and credentials.');
    }

    public function verify(array $payment): array {
        throw new RuntimeException('Official Telebirr payment verification is intentionally pending merchant documentation and credentials.');
    }
}

function payment_provider(): PaymentProvider {
    $mode = env_value('PAYMENT_MODE', 'mock');
    return $mode === 'official' ? new OfficialPaymentProvider() : new MockPaymentProvider();
}
