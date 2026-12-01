-- One schema and one user per service: services never read each other's tables.
CREATE DATABASE IF NOT EXISTS account;
CREATE DATABASE IF NOT EXISTS ledger;
CREATE DATABASE IF NOT EXISTS dealing;

CREATE USER IF NOT EXISTS 'account'@'%' IDENTIFIED BY 'local-account';
CREATE USER IF NOT EXISTS 'ledger'@'%' IDENTIFIED BY 'local-ledger';
CREATE USER IF NOT EXISTS 'dealing'@'%' IDENTIFIED BY 'local-dealing';

GRANT ALL PRIVILEGES ON account.* TO 'account'@'%';
GRANT ALL PRIVILEGES ON ledger.* TO 'ledger'@'%';
GRANT ALL PRIVILEGES ON dealing.* TO 'dealing'@'%';
