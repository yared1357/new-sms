# Telebirr Subscription Backend

This backend provides authentication, subscriptions, mock/official-payment scaffolding, and administration. It intentionally contains no SMS message or transaction tables and does not receive SMS data from the Android application.

## Requirements

- PHP 8.1+
- MySQL 8+
- PDO MySQL extension
- HTTPS in production

## Local setup with XAMPP

Keep the project at `Applications/XAMPP/xamppfiles/htdocs/sms` and start Apache and MySQL from XAMPP. From the project root, create the database and tables on a fresh install:

```bash
/Applications/XAMPP/xamppfiles/bin/mysql -u root < backend/schema.sql
```

For databases created before `super_admin` was added, run this once before provisioning:

```sql
ALTER TABLE admin_users MODIFY role ENUM('super_admin','admin','manager','viewer') NOT NULL DEFAULT 'admin';
```

Create or update an administrator account from the backend directory (the phone number is the sign-in ID):

```bash
/Applications/XAMPP/xamppfiles/bin/php create-admin.php "Local Admin" 5551234567 'replace-with-strong-password' admin
```

To provision a super-admin, use role `super_admin` in the same command. Choose a strong password before exposing the account outside local development.

The Android emulator API base URL is configured in `app/build.gradle.kts` as `http://10.0.2.2/sms/backend/`.

Open `http://localhost/sms/backend/login` to access the admin dashboard.

## API endpoints

- `POST api/register.php`
- `POST api/login.php`
- `POST api/logout.php`
- `GET api/user-profile.php`
- `GET api/subscription-status.php`
- `GET api/available-plans.php`
- `POST api/create-payment.php`
- `POST api/verify-payment.php`
- `POST api/payment-notify.php`

## Payments

`PAYMENT_MODE=mock` is for local development only. Mock verification activates a subscription only through the backend verification endpoint. It is rejected outside `APP_ENV=local`.

Official Telebirr credentials and provider-specific endpoints must be configured in `includes/payment-service.php` from official merchant documentation. Android never stores merchant secrets or activates subscriptions from a UI success message.

## Independence from SMS

The Android application continues to read Telebirr SMS directly with `ContentResolver`. SMS data is only kept in the Android ViewModel and is never sent to these APIs or stored in MySQL.
