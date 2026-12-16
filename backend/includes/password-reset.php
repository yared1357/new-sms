<?php

function verify_temporary_password(PDO $pdo, string $phone, string $code, bool $consume): bool {
    $ownsTransaction = !$pdo->inTransaction();
    if ($ownsTransaction) {
        $pdo->beginTransaction();
    }

    $finish = static function () use ($pdo, $ownsTransaction): void {
        if ($ownsTransaction) {
            $pdo->commit();
        }
    };

    try {
        $statement = $pdo->prepare(
            'SELECT r.code_hash, r.attempts, (r.expires_at > NOW()) AS is_unexpired
             FROM user_password_resets r
             JOIN users u ON u.id = r.user_id
             WHERE u.phone_number = ? AND u.account_status = ?
             FOR UPDATE'
        );
        $statement->execute([$phone, 'active']);
        $reset = $statement->fetch();
        if (!$reset) {
            $finish();
            return false;
        }

        if ((int) $reset['attempts'] >= 5 || !(bool) $reset['is_unexpired']) {
            $finish();
            return false;
        }

        if (!password_verify($code, $reset['code_hash'])) {
            $update = $pdo->prepare(
                'UPDATE user_password_resets r
                 JOIN users u ON u.id = r.user_id
                 SET r.attempts = LEAST(r.attempts + 1, 5)
                 WHERE u.phone_number = ?'
            );
            $update->execute([$phone]);
            $finish();
            return false;
        }

        if ($consume) {
            $delete = $pdo->prepare(
                'DELETE r FROM user_password_resets r
                 JOIN users u ON u.id = r.user_id
                 WHERE u.phone_number = ?'
            );
            $delete->execute([$phone]);
        }

        $finish();
        return true;
    } catch (Throwable $error) {
        if ($ownsTransaction && $pdo->inTransaction()) {
            $pdo->rollBack();
        }
        throw $error;
    }
}
