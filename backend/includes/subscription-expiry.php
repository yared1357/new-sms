<?php

function subscription_expiry_state(string $status, int $secondsRemaining): array {
    if ($status === 'suspended') {
        return ['class' => 'suspended', 'label' => 'Suspended'];
    }

    if ($status === 'pending') {
        return ['class' => 'pending', 'label' => 'Pending'];
    }

    if ($status === 'expired' || $secondsRemaining <= 0) {
        return ['class' => 'expired', 'label' => 'Expired'];
    }

    if ($secondsRemaining <= 7 * 24 * 60 * 60) {
        return ['class' => 'expiring', 'label' => 'Expiring soon'];
    }

    return ['class' => 'active', 'label' => 'Active'];
}

function format_subscription_countdown(string $status, int $secondsRemaining): string {
    if ($status === 'suspended') {
        return 'Access suspended';
    }

    if ($status === 'pending') {
        return 'Not started';
    }

    $seconds = abs($secondsRemaining);
    $days = intdiv($seconds, 86400);
    $hours = intdiv($seconds % 86400, 3600);
    $minutes = intdiv($seconds % 3600, 60);
    $duration = $days > 0
        ? "{$days}d {$hours}h"
        : ($hours > 0 ? "{$hours}h {$minutes}m" : "{$minutes}m");

    if ($status === 'expired' && $secondsRemaining > 0) {
        return 'Marked expired';
    }

    if ($secondsRemaining <= 0) {
        return "Expired {$duration} ago";
    }

    return "{$duration} left";
}
