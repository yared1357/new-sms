<?php
require_once __DIR__ . '/../config/database.php';
require_once __DIR__ . '/../config/config.php';
require_once __DIR__ . '/../includes/admin-auth.php';
require_admin(['admin', 'manager']);
$pdo = database();

if ($_SERVER['REQUEST_METHOD'] === 'POST') {
    $action = $_POST['action'] ?? '';
    $id = filter_var($_POST['id'] ?? null, FILTER_VALIDATE_INT);
    $message = 'invalid';

    if ($action === 'save') {
        $name = trim((string) ($_POST['plan_name'] ?? ''));
        $duration = filter_var($_POST['duration'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
        $price = filter_var($_POST['price'] ?? null, FILTER_VALIDATE_FLOAT);
        $description = trim((string) ($_POST['description'] ?? ''));

        if ($name !== '' && $duration !== false && $price !== false && $price >= 0) {
            if ($id) {
                $statement = $pdo->prepare('UPDATE subscription_plans SET plan_name=?, duration=?, price=?, description=? WHERE id=?');
                $statement->execute([$name, $duration, $price, $description ?: null, $id]);
                $message = $statement->rowCount() > 0 ? 'updated' : 'unchanged';
            } else {
                $pdo->prepare('INSERT INTO subscription_plans (plan_name,duration,price,description,is_active) VALUES (?,?,?,?,1)')
                    ->execute([$name, $duration, $price, $description ?: null]);
                $message = 'created';
            }
        }
    } elseif ($action === 'toggle' && $id) {
        $pdo->prepare('UPDATE subscription_plans SET is_active = NOT is_active WHERE id=?')->execute([$id]);
        $message = 'updated';
    } elseif ($action === 'delete' && $id) {
        try {
            $statement = $pdo->prepare('DELETE FROM subscription_plans WHERE id=?');
            $statement->execute([$id]);
            $message = $statement->rowCount() > 0 ? 'deleted' : 'not_found';
        } catch (PDOException $error) {
            if ($error->getCode() !== '23000') {
                throw $error;
            }
            $message = 'in_use';
        }
    }

    header('Location: plans.php?message=' . urlencode($message));
    exit;
}

$messages = [
    'created' => 'Plan created.',
    'updated' => 'Plan updated.',
    'unchanged' => 'No changes were made to the plan.',
    'deleted' => 'Plan deleted.',
    'not_found' => 'That plan could not be found.',
    'in_use' => 'This plan cannot be deleted because it is linked to subscriptions or payments.',
    'invalid' => 'Please provide a plan name, a valid duration, and a non-negative price.',
];
$message = $messages[$_GET['message'] ?? ''] ?? null;

$editingPlan = null;
$editId = filter_var($_GET['edit'] ?? null, FILTER_VALIDATE_INT);
if ($editId) {
    $statement = $pdo->prepare('SELECT * FROM subscription_plans WHERE id=?');
    $statement->execute([$editId]);
    $editingPlan = $statement->fetch() ?: null;
    if (!$editingPlan) {
        $message = $messages['not_found'];
    }
}

$plans = $pdo->query('SELECT * FROM subscription_plans ORDER BY duration ASC')->fetchAll();
?>
<!doctype html>
<html lang="en">
<head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width,initial-scale=1">
    <title>Plans</title>
    <link rel="stylesheet" href="../assets/css/admin.css">
    <style>
        .plan-editor { margin-bottom: 20px; text-align: right; }
        .plan-editor > summary { display: inline-flex; align-items: center; gap: 8px; padding: 11px 16px; border-radius: 8px; background: var(--primary); color: #fff; cursor: pointer; font-weight: 700; list-style: none; box-shadow: 0 2px 5px #14362924; transition: background .15s, transform .15s; }
        .plan-editor > summary:hover { background: #105637; transform: translateY(-1px); }
        .plan-editor > summary::before { content: "+"; font-size: 19px; line-height: 1; }
        .plan-editor > summary::-webkit-details-marker { display: none; }
        .plan-editor[open] > summary::before { content: "−"; }
        .plan-editor-panel { max-width: 620px; margin: 14px 0 0 auto; padding: 24px; text-align: left; background: var(--panel); border: 1px solid var(--line); border-radius: 12px; box-shadow: 0 8px 24px #17212b0d; }
        .plan-form-heading { margin-bottom: 20px; }
        .plan-form-heading h2 { margin: 0 0 5px; font-size: 19px; }
        .plan-form-heading p { margin: 0; color: var(--muted); font-size: 14px; line-height: 1.5; }
        .plan-editor .plan-form { display: grid; gap: 16px; margin: 0; }
        .plan-field { display: grid; gap: 7px; color: #2563a6; font-size: 14px; font-weight: 700; }
        .plan-field input, .plan-field textarea { width: 100%; padding: 11px 12px; border: 1px solid #d0d5dd; border-radius: 7px; background: #fff; color: var(--text); font-size: 15px; transition: border-color .15s, box-shadow .15s; }
        .plan-field input:focus, .plan-field textarea:focus { outline: none; border-color: #166b45; box-shadow: 0 0 0 3px #166b4520; }
        .plan-field textarea { min-height: 88px; resize: vertical; font: inherit; font-weight: 400; }
        .plan-field small { color: var(--muted); font-size: 12px; font-weight: 400; }
        .plan-form-actions { display: flex; align-items: center; gap: 10px; padding-top: 4px; }
        .plan-form-actions button, .cancel-button { min-height: 40px; padding: 10px 15px; border-radius: 7px; font-weight: 700; }
        .plan-form-actions button { width: fit-content; }
        .cancel-button { display: inline-flex; align-items: center; background: #b42318; color: #fff; text-decoration: none; }
        .cancel-button:hover { background: #912018; }
        .edit-button { display: inline-block; padding: 7px 10px; border-radius: 6px; background: #1570ef; color: #fff; text-decoration: none; }
        .plan-status { display: inline-block; padding: 4px 9px; border-radius: 999px; font-size: 13px; }
        .plan-status.enabled, .enable-button { background: #dff3e6; color: #17633a; }
        .plan-status.disabled, .disable-button { background: #fee4e2; color: #b42318; }
        .enable-button, .disable-button { padding: 7px 10px; }
        .description-cell { min-width: 180px; white-space: normal; }
        .notice { margin: 0 0 12px; transition: opacity .3s ease; }
        .notice.error { color: #b42318; }
        .notice.is-dismissing { opacity: 0; }
        .delete-button { background: #b42318; }
        .confirm-dialog { width: min(440px, calc(100% - 32px)); padding: 0; border: 0; border-radius: 12px; color: var(--text); box-shadow: 0 24px 64px #10182840; }
        .confirm-dialog::backdrop { background: #10182880; backdrop-filter: blur(2px); }
        .confirm-content { padding: 24px; }
        .confirm-content h2 { margin: 0 0 8px; font-size: 20px; }
        .confirm-content p { margin: 0; color: var(--muted); line-height: 1.5; }
        .confirm-actions { display: flex; justify-content: center; gap: 10px; margin-top: 24px; }
        .confirm-cancel { padding: 9px 13px; border: 1px solid var(--line); background: #fff; color: var(--text); }
        .confirm-proceed.danger { background: #b42318; }
        .confirm-proceed.danger:hover { background: #912018; }
        @media (max-width: 600px) {
            .plan-editor-panel { padding: 18px; }
            .plan-form-actions { flex-wrap: wrap; }
        }
    </style>
</head>
<body>
    <aside class="sidebar">
        <h2>System Admin</h2>
        <a href="dashboard.php">Overview</a>
        <a href="users.php">Users</a>
        <a href="subscriptions.php">Subscriptions</a>
        <a class="active" href="plans.php">Plans</a>
        <a href="payments.php">Payments</a>
        <a href="reports.php">Reports</a>
    </aside>
    <main class="main">
        <header><h1>Subscription Plans</h1></header>

        <?php if ($message): ?>
            <p class="notice<?= in_array($_GET['message'] ?? '', ['invalid', 'in_use', 'not_found'], true) ? ' error' : ' success' ?>" role="status"><?= htmlspecialchars($message) ?></p>
        <?php endif; ?>

        <details class="plan-editor" id="plan-editor"<?= $editingPlan ? ' open' : '' ?>>
            <summary><?= $editingPlan ? 'Edit Plan' : 'Add Plan' ?></summary>
            <section class="plan-editor-panel" aria-label="<?= $editingPlan ? 'Edit plan details' : 'New plan details' ?>">
                <div class="plan-form-heading">
                    <h2><?= $editingPlan ? 'Update your plan' : 'Create a subscription plan' ?></h2>
                </div>
                <form class="plan-form" method="post">
                    <input type="hidden" name="action" value="save">
                    <?php if ($editingPlan): ?>
                        <input type="hidden" name="id" value="<?= (int) $editingPlan['id'] ?>">
                    <?php endif; ?>
                    <label class="plan-field">
                        Plan name
                        <input name="plan_name" placeholder="e.g. Monthly Subscription" required maxlength="80" value="<?= htmlspecialchars($editingPlan['plan_name'] ?? '') ?>">
                    </label>
                    <label class="plan-field">
                        Duration
                        <input name="duration" type="number" min="1" placeholder="30" required value="<?= htmlspecialchars((string) ($editingPlan['duration'] ?? '')) ?>">
                    </label>
                    <label class="plan-field">
                        Price (ETB)
                        <input name="price" type="number" min="0" step="0.01" placeholder="400.00" required value="<?= htmlspecialchars((string) ($editingPlan['price'] ?? '')) ?>">
                    </label>
                    <label class="plan-field">
                        Description (optional)
                        <textarea name="description" placeholder="Briefly explain what customers get with this plan." maxlength="255"><?= htmlspecialchars($editingPlan['description'] ?? '') ?></textarea>
                    </label>
                    <div class="plan-form-actions">
                        <button type="submit"><?= $editingPlan ? 'Save Changes' : 'Create Plan' ?></button>
                        <?php if ($editingPlan): ?>
                            <a class="cancel-button" href="plans.php">Cancel</a>
                        <?php endif; ?>
                    </div>
                </form>
            </section>
        </details>

        <div class="table-wrap">
            <table>
                <thead>
                    <tr><th>Name</th><th>Duration</th><th>Price</th><th>Description</th><th>Active</th><th>Actions</th></tr>
                </thead>
                <tbody>
                    <?php foreach ($plans as $plan): ?>
                        <tr>
                            <td><?= htmlspecialchars($plan['plan_name']) ?></td>
                            <td><?= (int) $plan['duration'] ?> days</td>
                            <td>ETB <?= number_format((float) $plan['price'], 2) ?></td>
                            <td class="description-cell"><?= htmlspecialchars($plan['description'] ?? '') ?: '—' ?></td>
                            <td><span class="plan-status <?= $plan['is_active'] ? 'enabled' : 'disabled' ?>"><?= $plan['is_active'] ? 'Enabled' : 'Disabled' ?></span></td>
                            <td>
                                <div class="inline-actions">
                                    <a class="edit-button" href="plans.php?edit=<?= (int) $plan['id'] ?>#plan-editor">Edit</a>
                                    <form method="post" data-confirm-title="<?= $plan['is_active'] ? 'Disable plan?' : 'Enable plan?' ?>" data-confirm-message="Are you sure you want to <?= $plan['is_active'] ? 'disable' : 'enable' ?> <?= htmlspecialchars($plan['plan_name'], ENT_QUOTES) ?>?">
                                        <input type="hidden" name="action" value="toggle">
                                        <input type="hidden" name="id" value="<?= (int) $plan['id'] ?>">
                                        <button class="<?= $plan['is_active'] ? 'disable-button' : 'enable-button' ?>" type="submit"><?= $plan['is_active'] ? 'Disable' : 'Enable' ?></button>
                                    </form>
                                    <form method="post" data-confirm-title="Delete plan?" data-confirm-message="Are you sure you want to delete <?= htmlspecialchars($plan['plan_name'], ENT_QUOTES) ?>? This cannot be undone. Plans linked to subscriptions or payments cannot be deleted.">
                                        <input type="hidden" name="action" value="delete">
                                        <input type="hidden" name="id" value="<?= (int) $plan['id'] ?>">
                                        <button class="delete-button" type="submit">Delete</button>
                                    </form>
                                </div>
                            </td>
                        </tr>
                    <?php endforeach; ?>
                </tbody>
            </table>
        </div>
    </main>
    <dialog class="confirm-dialog" id="plan-confirm-dialog" aria-labelledby="confirm-title" aria-describedby="confirm-message">
        <div class="confirm-content">
            <h2 id="confirm-title">Confirm action</h2>
            <p id="confirm-message"></p>
            <div class="confirm-actions">
                <button class="confirm-cancel" type="button" data-confirm-cancel>Cancel</button>
                <button class="confirm-proceed" type="button" data-confirm-proceed>Continue</button>
            </div>
        </div>
    </dialog>
    <script>
        (() => {
            document.querySelectorAll('.notice.success').forEach((notice) => {
                window.setTimeout(() => {
                    notice.classList.add('is-dismissing');
                    window.setTimeout(() => notice.remove(), 300);
                }, 4000);
            });

            const dialog = document.getElementById('plan-confirm-dialog');
            const title = document.getElementById('confirm-title');
            const message = document.getElementById('confirm-message');
            const cancel = dialog.querySelector('[data-confirm-cancel]');
            const proceed = dialog.querySelector('[data-confirm-proceed]');
            let pendingForm = null;

            document.querySelectorAll('form[data-confirm-title]').forEach((form) => {
                form.addEventListener('submit', (event) => {
                    if (form.dataset.confirmed === 'true') {
                        delete form.dataset.confirmed;
                        return;
                    }

                    event.preventDefault();
                    pendingForm = form;
                    title.textContent = form.dataset.confirmTitle;
                    message.textContent = form.dataset.confirmMessage;
                    const isDelete = form.querySelector('input[name="action"]')?.value === 'delete';
                    proceed.textContent = isDelete ? 'Delete plan' : 'Confirm';
                    proceed.classList.toggle('danger', isDelete || form.querySelector('input[name="action"]')?.value === 'toggle' && form.dataset.confirmTitle.startsWith('Disable'));
                    dialog.showModal();
                });
            });

            cancel.addEventListener('click', () => dialog.close());
            dialog.addEventListener('close', () => {
                pendingForm = null;
                proceed.classList.remove('danger');
            });
            proceed.addEventListener('click', () => {
                if (!pendingForm) return;
                const form = pendingForm;
                pendingForm = null;
                form.dataset.confirmed = 'true';
                dialog.close();
                form.requestSubmit();
            });
        })();
    </script>
</body>
</html>
