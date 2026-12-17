<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
$admin = require_admin(['admin', 'manager']);
$pdo = database();

$csrfToken = $_SESSION['users_csrf_token'] ??= bin2hex(random_bytes(32));
$message = '';
$error = '';
$resetCode = $_SESSION['user_reset_code'] ?? null;
unset($_SESSION['user_reset_code']);

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $action = $_POST['action'] ?? '';
    $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);

    if (!hash_equals($csrfToken, (string) ($_POST['csrf_token'] ?? ''))) {
        $error = 'Your session expired. Reload the page and try again.';
    } elseif ($action === 'reset-password' && $id && $admin['role'] === 'super_admin') {
        $userQuery = $pdo->prepare('SELECT id, full_name, phone_number, account_status FROM users WHERE id=?');
        $userQuery->execute([$id]);
        $user = $userQuery->fetch();
        if (!$user || $user['account_status'] !== 'active') {
            $error = 'Password reset codes can only be generated for an existing active user.';
        } else {
            $pdo->beginTransaction();
            try {
                $code = (string) random_int(100000, 999999);
                $resetQuery = $pdo->prepare(
                    'INSERT INTO user_password_resets (user_id, code_hash, expires_at, attempts, created_by)
                     VALUES (?, ?, DATE_ADD(NOW(), INTERVAL 15 MINUTE), 0, ?)
                     ON DUPLICATE KEY UPDATE code_hash=VALUES(code_hash), expires_at=VALUES(expires_at),
                        attempts=0, created_by=VALUES(created_by), created_at=CURRENT_TIMESTAMP'
                );
                $resetQuery->execute([(int) $user['id'], password_hash($code, PASSWORD_DEFAULT), (int) $admin['id']]);

                require_once __DIR__ . '/../includes/auth.php';
                revoke_user_tokens((int) $user['id']);

                $audit = $pdo->prepare(
                    "INSERT INTO audit_logs (actor_type, actor_id, action, entity_type, entity_id, details)
                     VALUES ('admin', ?, 'user_password_reset_generated', 'user', ?, ?)"
                );
                $audit->execute([
                    (int) $admin['id'],
                    (int) $user['id'],
                    json_encode(['expires_in_minutes' => 15], JSON_THROW_ON_ERROR),
                ]);
                $pdo->commit();

                $_SESSION['user_reset_code'] = [
                    'code' => $code,
                    'name' => $user['full_name'],
                    'phone' => $user['phone_number'],
                ];
                header('Location: users.php?message=reset_generated');
                exit;
            } catch (Throwable $exception) {
                if ($pdo->inTransaction()) {
                    $pdo->rollBack();
                }
                throw $exception;
            }
        }
    } elseif ($id && in_array($action, ['suspend', 'activate'], true)) {
        $status = $action === 'activate' ? 'active' : 'suspended';
        $statement = $pdo->prepare('UPDATE users SET account_status = ? WHERE id = ?');
        $statement->execute([$status, $id]);
        header('Location: users.php');
        exit;
    } else {
        $error = 'This action is not permitted.';
    }
}

$query = trim((string) ($_GET['q'] ?? ''));
if ($query !== '') {
    $like = '%' . $query . '%';
    $statement = $pdo->prepare('SELECT * FROM users WHERE full_name LIKE ? OR phone_number LIKE ? ORDER BY created_at DESC');
    $statement->execute([$like, $like]);
} else {
    $statement = $pdo->query('SELECT * FROM users ORDER BY created_at DESC');
}
$users = $statement->fetchAll();

if (($_GET['message'] ?? '') === 'reset_generated' && !$resetCode) {
    $message = 'A temporary password was generated. It is only shown once; generate a new one if you did not copy it.';
}
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Users</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
    <style>
        .user-notice { margin: 0 0 14px; padding: 12px 14px; border-radius: 7px; background: #dff3e6; color: #17633a; }
        .user-notice.error { background: #fee4e2; color: #b42318; }
        .reset-result { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; padding: 16px; background: #eff6ff; border: 1px solid #bfdbfe; border-radius: 10px; }
        .reset-result p { margin: 4px 0 0; color: #475467; }
        .reset-code { padding: 7px 10px; border-radius: 6px; background: #fff; color: #1d4ed8; font: 700 20px/1.2 monospace; letter-spacing: 3px; }
        .reset-result-actions { display: flex; gap: 8px; margin-left: auto; }
        .reset-result-actions button { background: #1d4ed8; }
        .user-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
        .user-actions button { padding: 7px 9px; }
        .user-status-action { background: #b42318; }
        .user-status-action.activate { background: #16834a; }
        .reset-password-button { background: #1d4ed8; }
        .user-confirm { width: min(440px, calc(100% - 32px)); padding: 0; border: 0; border-radius: 12px; color: var(--text); box-shadow: 0 24px 64px #10182840; }
        .user-confirm::backdrop { background: #10182880; backdrop-filter: blur(2px); }
        .user-confirm-content { padding: 24px; }
        .user-confirm-content h2 { margin: 0 0 8px; font-size: 20px; }
        .user-confirm-content p { margin: 0; color: var(--muted); line-height: 1.5; }
        .user-confirm-actions { display: flex; justify-content: center; gap: 10px; margin-top: 24px; }
        .user-confirm-cancel { padding: 9px 13px; border: 1px solid var(--line); background: #fff; color: var(--text); }
        .user-confirm-proceed.danger { background: #b42318; }
        @media (max-width: 650px) {
            .reset-result { align-items: flex-start; flex-direction: column; }
            .reset-result-actions { margin-left: 0; }
        }
    </style>
</head>
<body>
    <aside class="sidebar">
        <h2>System Admin</h2>
        <a href="dashboard.php">Overview</a>
        <a class="active" href="users.php">Users</a>
        <a href="subscriptions.php">Subscriptions</a>
        <a href="plans.php">Plans</a>
        <a href="payments.php">Payments</a>
        <a href="reports.php">Reports</a>
    </aside>
    <main class="main">
        <header><h1>Registered Users</h1></header>
        <?php if ($message !== ''): ?><p class="user-notice" role="status"><?= htmlspecialchars($message) ?></p><?php endif; ?>
        <?php if ($error !== ''): ?><p class="user-notice error" role="alert"><?= htmlspecialchars($error) ?></p><?php endif; ?>

        <?php if ($resetCode): ?>
            <?php $resetMessage = "Your temporary password is {$resetCode['code']}. It expires in 15 minutes. Sign in with your phone number and this code, then choose a new password."; ?>
            <section class="reset-result" aria-live="polite">
                <div>
                    <strong>Temporary password for <?= htmlspecialchars($resetCode['name']) ?></strong>
                    <p class="reset-code" id="reset-code"><?= htmlspecialchars($resetCode['code']) ?></p>
                    <p>Expires in 15 minutes. Give the user this code; it is displayed only once.</p>
                </div>
                <div class="reset-result-actions">
                    <button type="button" id="copy-reset-code" data-code="<?= htmlspecialchars($resetCode['code'], ENT_QUOTES) ?>">Copy code</button>
                    <button type="button" id="copy-reset-message" data-message="<?= htmlspecialchars($resetMessage, ENT_QUOTES) ?>">Copy message</button>
                </div>
            </section>
        <?php endif; ?>

        <form class="toolbar">
            <input name="q" value="<?= htmlspecialchars($query) ?>" placeholder="Search name or phone">
            <button type="submit">Search</button>
        </form>

        <div class="table-wrap">
            <table>
                <thead><tr><th>Name</th><th>Phone</th><th>Account Status</th><th>Created</th><th>Actions</th></tr></thead>
                <tbody>
                    <?php foreach ($users as $user): ?>
                        <tr>
                            <td><?= htmlspecialchars($user['full_name']) ?></td>
                            <td><?= htmlspecialchars($user['phone_number']) ?></td>
                            <td><span class="badge <?= htmlspecialchars($user['account_status']) ?>"><?= htmlspecialchars($user['account_status']) ?></span></td>
                            <td><?= htmlspecialchars($user['created_at']) ?></td>
                            <td>
                                <div class="user-actions">
                                    <form method="post" data-user-confirm-form>
                                        <input type="hidden" name="csrf_token" value="<?= htmlspecialchars($csrfToken, ENT_QUOTES) ?>">
                                        <input type="hidden" name="id" value="<?= (int) $user['id'] ?>">
                                        <input type="hidden" name="action" value="<?= $user['account_status'] === 'active' ? 'suspend' : 'activate' ?>">
                                        <?php if ($user['account_status'] === 'active'): ?>
                                            <button class="user-status-action" type="submit"
                                                data-confirm-title="Suspend user?"
                                                data-confirm-message="Are you sure you want to suspend <?= htmlspecialchars($user['full_name'], ENT_QUOTES) ?>? They will lose access to their account.">Suspend</button>
                                        <?php else: ?>
                                            <button class="user-status-action activate" type="submit"
                                                data-confirm-title="Activate user?"
                                                data-confirm-message="Are you sure you want to activate <?= htmlspecialchars($user['full_name'], ENT_QUOTES) ?>? They will regain access to their account.">Activate</button>
                                        <?php endif; ?>
                                    </form>
                                    <?php if ($admin['role'] === 'super_admin' && $user['account_status'] === 'active'): ?>
                                        <form method="post" onsubmit="return confirm('Generate a new temporary password for this user? Any existing reset code will stop working.');">
                                            <input type="hidden" name="csrf_token" value="<?= htmlspecialchars($csrfToken, ENT_QUOTES) ?>">
                                            <input type="hidden" name="id" value="<?= (int) $user['id'] ?>">
                                            <input type="hidden" name="action" value="reset-password">
                                            <button class="reset-password-button" type="submit">Generate Reset Code</button>
                                        </form>
                                    <?php else: ?>
                                        <span aria-label="No password reset action available">—</span>
                                    <?php endif; ?>
                                </div>
                            </td>
                        </tr>
                    <?php endforeach; ?>
                </tbody>
            </table>
        </div>
    </main>
    <dialog class="user-confirm" id="user-confirm" aria-labelledby="user-confirm-title" aria-describedby="user-confirm-message">
        <div class="user-confirm-content">
            <h2 id="user-confirm-title">Confirm action</h2>
            <p id="user-confirm-message"></p>
            <div class="user-confirm-actions">
                <button class="user-confirm-cancel" type="button" data-user-confirm-cancel>Cancel</button>
                <button class="user-confirm-proceed" type="button" data-user-confirm-proceed>Proceed</button>
            </div>
        </div>
    </dialog>
    <script>
        (() => {
            const dialog = document.getElementById('user-confirm');
            const title = document.getElementById('user-confirm-title');
            const message = document.getElementById('user-confirm-message');
            const cancel = dialog.querySelector('[data-user-confirm-cancel]');
            const proceed = dialog.querySelector('[data-user-confirm-proceed]');
            let pendingForm = null;
            let pendingButton = null;

            document.querySelectorAll('form[data-user-confirm-form]').forEach((form) => {
                form.addEventListener('submit', (event) => {
                    if (form.dataset.confirmed === 'true') {
                        delete form.dataset.confirmed;
                        return;
                    }

                    const button = event.submitter;
                    if (!button?.dataset.confirmTitle) return;
                    event.preventDefault();
                    pendingForm = form;
                    pendingButton = button;
                    title.textContent = button.dataset.confirmTitle;
                    message.textContent = button.dataset.confirmMessage;
                    proceed.classList.toggle('danger', form.querySelector('[name="action"]').value === 'suspend');
                    dialog.showModal();
                });
            });

            cancel.addEventListener('click', () => dialog.close());
            dialog.addEventListener('close', () => {
                pendingForm = null;
                pendingButton = null;
                proceed.classList.remove('danger');
            });
            proceed.addEventListener('click', () => {
                if (!pendingForm || !pendingButton) return;
                const form = pendingForm;
                const button = pendingButton;
                pendingForm = null;
                pendingButton = null;
                form.dataset.confirmed = 'true';
                dialog.close();
                form.requestSubmit(button);
            });
        })();
    </script>
    <?php if ($resetCode): ?>
        <script>
            document.getElementById('copy-reset-code').addEventListener('click', async () => {
                await navigator.clipboard.writeText(document.getElementById('copy-reset-code').dataset.code);
                document.getElementById('copy-reset-code').textContent = 'Copied';
            });
            document.getElementById('copy-reset-message').addEventListener('click', async () => {
                await navigator.clipboard.writeText(document.getElementById('copy-reset-message').dataset.message);
                document.getElementById('copy-reset-message').textContent = 'Copied';
            });
        </script>
    <?php endif; ?>
</body>
</html>
