-- 建表、索引和触发器可重复初始化，现有数据会保留。
CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY,
    student_number TEXT UNIQUE CHECK (student_number IS NULL OR length(trim(student_number)) > 0),
    username TEXT NOT NULL UNIQUE CHECK (length(trim(username)) > 0),
    password_hash TEXT NOT NULL CHECK (length(password_hash) > 0),
    password_salt TEXT NOT NULL CHECK (length(password_salt) > 0),
    role TEXT NOT NULL CHECK (role IN ('STUDENT', 'ADMIN')),
    nickname TEXT NOT NULL CHECK (length(trim(nickname)) > 0),
    contact TEXT,
    status TEXT NOT NULL CHECK (status IN ('ACTIVE', 'DISABLED')),
    created_at TEXT NOT NULL,
    CHECK (role <> 'STUDENT' OR student_number IS NOT NULL)
);

CREATE TABLE IF NOT EXISTS items (
    id INTEGER PRIMARY KEY,
    publisher_id INTEGER NOT NULL REFERENCES users(id),
    type TEXT NOT NULL CHECK (type IN ('LOST', 'FOUND')),
    name TEXT NOT NULL CHECK (length(trim(name)) > 0),
    category TEXT NOT NULL CHECK (category IN ('ELECTRONICS', 'ID_CARDS', 'STUDY_SUPPLIES',
        'DAILY_NECESSITIES', 'CLOTHING_ACCESSORIES', 'KEYS', 'OTHER')),
    location TEXT NOT NULL CHECK (length(trim(location)) > 0),
    event_date TEXT NOT NULL,
    description TEXT NOT NULL,
    verification_detail TEXT,
    image_path TEXT,
    status TEXT NOT NULL CHECK (status IN ('PENDING_REVIEW', 'PUBLISHED', 'CLAIM_VERIFYING',
        'RECOVERED', 'REJECTED', 'CLOSED')),
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS claims (
    id INTEGER PRIMARY KEY,
    item_id INTEGER NOT NULL REFERENCES items(id),
    applicant_id INTEGER NOT NULL REFERENCES users(id),
    lost_item_id INTEGER REFERENCES items(id),
    evidence TEXT NOT NULL CHECK (length(trim(evidence)) > 0),
    status TEXT NOT NULL CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED',
        'RETURNED', 'WITHDRAWN')),
    review_note TEXT,
    reviewer_id INTEGER REFERENCES users(id),
    created_at TEXT NOT NULL,
    reviewed_at TEXT
);

CREATE TABLE IF NOT EXISTS notifications (
    id INTEGER PRIMARY KEY,
    user_id INTEGER NOT NULL REFERENCES users(id),
    title TEXT NOT NULL CHECK (length(trim(title)) > 0),
    content TEXT NOT NULL,
    type TEXT NOT NULL CHECK (type IN ('SYSTEM', 'ITEM_REVIEW', 'CLAIM_REVIEW', 'RETURN_CONFIRMATION')),
    is_read INTEGER NOT NULL DEFAULT 0 CHECK (is_read IN (0, 1)),
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS operation_logs (
    id INTEGER PRIMARY KEY,
    operator_id INTEGER NOT NULL REFERENCES users(id),
    operation_type TEXT NOT NULL CHECK (length(trim(operation_type)) > 0),
    description TEXT NOT NULL,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS match_settings (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    normal INTEGER NOT NULL CHECK (normal BETWEEN 1 AND 100),
    high INTEGER NOT NULL CHECK (high BETWEEN normal AND 100)
);

CREATE TABLE IF NOT EXISTS item_closures (
    item_id INTEGER PRIMARY KEY REFERENCES items(id),
    operator_id INTEGER NOT NULL REFERENCES users(id),
    reason TEXT NOT NULL CHECK (length(trim(reason)) > 0),
    created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_items_publisher ON items(publisher_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_items_search ON items(status, type, category, event_date);
CREATE INDEX IF NOT EXISTS idx_claims_item ON claims(item_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_claims_applicant ON claims(applicant_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_claims_lost_item ON claims(lost_item_id);
CREATE INDEX IF NOT EXISTS idx_claims_reviewer ON claims(reviewer_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_operation_logs_operator ON operation_logs(operator_id, created_at DESC, id DESC);

-- 外键保证被引用的记录存在，触发器再约束所引用物品的类型。
CREATE TRIGGER IF NOT EXISTS claims_check_types_on_insert
BEFORE INSERT ON claims
WHEN EXISTS (SELECT 1 FROM items WHERE id = NEW.item_id AND type <> 'FOUND')
  OR EXISTS (SELECT 1 FROM items WHERE id = NEW.lost_item_id AND type <> 'LOST')
BEGIN
    SELECT RAISE(ABORT, '认领目标必须是招领启事，关联启事必须是寻物启事');
END;

CREATE TRIGGER IF NOT EXISTS claims_check_types_on_update
BEFORE UPDATE OF item_id, lost_item_id ON claims
WHEN EXISTS (SELECT 1 FROM items WHERE id = NEW.item_id AND type <> 'FOUND')
  OR EXISTS (SELECT 1 FROM items WHERE id = NEW.lost_item_id AND type <> 'LOST')
BEGIN
    SELECT RAISE(ABORT, '认领目标必须是招领启事，关联启事必须是寻物启事');
END;

CREATE TRIGGER IF NOT EXISTS items_preserve_type
BEFORE UPDATE OF type ON items
WHEN NEW.type <> OLD.type
BEGIN
    SELECT RAISE(ABORT, '已保存的物品类型不可更改');
END;
