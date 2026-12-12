-- ============================================================================
-- HISABNEXA – SMART BUSINESS MANAGER (BANGLADESH)
-- Complete PostgreSQL + Supabase RLS + Atomic RPC Schema (30 Tables)
-- Run this script in your Supabase Project SQL Editor.
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ----------------------------------------------------------------------------
-- 1. CORE IDENTITY, ROLES & PERMISSIONS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.roles (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL UNIQUE,
    description TEXT,
    is_system BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO public.roles (id, name, description, is_system) VALUES
    ('super_admin', 'Super Admin', 'Platform administrator managing subscriptions and settings', TRUE),
    ('business_owner', 'Business Owner', 'Full access to own business data, staff, and financial reports', TRUE),
    ('manager', 'Manager', 'Operations manager with configurable access to purchase prices and reports', TRUE),
    ('sales_staff', 'Sales Staff', 'POS sales & customer collection without purchase price or profit access', TRUE),
    ('accountant', 'Accountant', 'Accounting, cashbook, expenses, income, and financial reports', TRUE)
ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.permissions (
    key TEXT PRIMARY KEY,
    label TEXT NOT NULL,
    category TEXT NOT NULL
);

INSERT INTO public.permissions (key, label, category) VALUES
    ('view_purchase_price', 'View Purchase Price', 'Security'),
    ('view_profit', 'View Profit & Margins', 'Security'),
    ('edit_sale_price', 'Edit Selling Price in POS', 'Sales'),
    ('manage_purchases', 'Create & Manage Purchases', 'Purchases'),
    ('manage_inventory', 'Adjust Stock & Inventory', 'Inventory'),
    ('view_financial_reports', 'View Financial Reports', 'Reports'),
    ('manage_business_settings', 'Edit Business Settings', 'Admin'),
    ('manage_staff', 'Manage Staff & Permissions', 'Admin'),
    ('allow_negative_stock', 'Sell Below Zero Stock', 'Inventory')
ON CONFLICT (key) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL,
    email TEXT,
    mobile_number TEXT,
    avatar_url TEXT,
    system_role TEXT NOT NULL DEFAULT 'business_owner' REFERENCES public.roles(id),
    is_suspended BOOLEAN NOT NULL DEFAULT FALSE,
    preferred_language TEXT NOT NULL DEFAULT 'en' CHECK (preferred_language IN ('en', 'bn')),
    theme_mode TEXT NOT NULL DEFAULT 'light' CHECK (theme_mode IN ('light', 'dark', 'system')),
    accent_color TEXT NOT NULL DEFAULT 'deep_blue',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Phone normalization & uniqueness (disables OTP / email verification requirements)
CREATE OR REPLACE FUNCTION public.normalize_phone(p_phone TEXT)
RETURNS TEXT
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
    v_clean TEXT;
    v_digits TEXT;
BEGIN
    IF p_phone IS NULL OR BTRIM(p_phone) = '' THEN
        RETURN NULL;
    END IF;
    v_clean := REGEXP_REPLACE(BTRIM(p_phone), '[\s\-\(\)]', '', 'g');
    v_digits := REGEXP_REPLACE(v_clean, '[^0-9]', '', 'g');
    IF LENGTH(v_digits) < 10 THEN
        RETURN v_clean;
    END IF;
    IF v_digits LIKE '00%' AND LENGTH(v_digits) > 10 THEN
        RETURN '+' || SUBSTRING(v_digits FROM 3);
    ELSIF v_digits LIKE '880%' AND LENGTH(v_digits) = 13 THEN
        RETURN '+' || v_digits;
    ELSIF v_digits LIKE '01%' AND LENGTH(v_digits) = 11 THEN
        RETURN '+88' || v_digits;
    ELSE
        RETURN '+' || v_digits;
    END IF;
END;
$$;

CREATE UNIQUE INDEX IF NOT EXISTS idx_profiles_mobile_unique
    ON public.profiles (public.normalize_phone(mobile_number))
    WHERE mobile_number IS NOT NULL AND BTRIM(mobile_number) <> '';

CREATE OR REPLACE FUNCTION public.normalize_profile_phone_trigger()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.mobile_number IS NOT NULL AND BTRIM(NEW.mobile_number) <> '' THEN
        NEW.mobile_number := public.normalize_phone(NEW.mobile_number);
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_profiles_normalize_phone ON public.profiles;
CREATE TRIGGER trg_profiles_normalize_phone
    BEFORE INSERT OR UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.normalize_profile_phone_trigger();

-- Enforce at most one super_admin account across the entire database
CREATE UNIQUE INDEX IF NOT EXISTS idx_profiles_single_super_admin
    ON public.profiles ((system_role))
    WHERE system_role = 'super_admin';

-- Auto-confirm phone+password accounts & single first-time admin setup (zero OTP)
CREATE OR REPLACE FUNCTION public.handle_phone_auth_no_otp()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_raw_phone TEXT;
    v_norm_phone TEXT;
    v_is_admin_setup BOOLEAN := COALESCE(NEW.raw_user_meta_data ->> 'admin_setup', '') = 'true';
BEGIN
    IF v_is_admin_setup THEN
        IF EXISTS (SELECT 1 FROM public.profiles WHERE system_role = 'super_admin') THEN
            RAISE EXCEPTION 'Super Admin already initialized. Unauthorized admin creation is forbidden.';
        END IF;
        IF NEW.email IS NULL OR BTRIM(NEW.email) = '' OR NEW.email LIKE '%@phone.hisabnexa.local' THEN
            RAISE EXCEPTION 'A valid admin email address is required for first-time setup.';
        END IF;
        NEW.email := LOWER(BTRIM(NEW.email));
        NEW.email_confirmed_at := COALESCE(NEW.email_confirmed_at, NOW());
        RETURN NEW;
    END IF;

    v_raw_phone := COALESCE(
        NULLIF(NEW.phone, ''),
        NULLIF(NEW.raw_user_meta_data ->> 'mobile_number', '')
    );
    IF v_raw_phone IS NOT NULL THEN
        v_norm_phone := public.normalize_phone(v_raw_phone);
        IF EXISTS (
            SELECT 1 FROM public.profiles
            WHERE public.normalize_phone(mobile_number) = v_norm_phone
              AND id <> NEW.id
        ) THEN
            RAISE EXCEPTION 'An account with this phone number already exists';
        END IF;
        NEW.phone := v_norm_phone;
        NEW.phone_confirmed_at := COALESCE(NEW.phone_confirmed_at, NOW());
    END IF;

    -- Completely bypass email/OTP verification for phone-password accounts
    IF NEW.email LIKE '%@phone.hisabnexa.local' THEN
        NEW.email_confirmed_at := COALESCE(NEW.email_confirmed_at, NOW());
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_auth_users_phone_no_otp ON auth.users;
CREATE TRIGGER trg_auth_users_phone_no_otp
    BEFORE INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_phone_auth_no_otp();

CREATE OR REPLACE FUNCTION public.handle_new_auth_user_profile()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_phone TEXT;
    v_name TEXT;
    v_email TEXT;
    v_is_admin_setup BOOLEAN := COALESCE(NEW.raw_user_meta_data ->> 'admin_setup', '') = 'true';
    v_role TEXT := 'business_owner';
BEGIN
    v_phone := public.normalize_phone(COALESCE(NEW.phone, NEW.raw_user_meta_data ->> 'mobile_number'));
    v_email := CASE
        WHEN NEW.email IS NOT NULL AND NEW.email NOT LIKE '%@phone.hisabnexa.local' THEN LOWER(BTRIM(NEW.email))
        ELSE NULL
    END;
    v_name := COALESCE(NULLIF(NEW.raw_user_meta_data ->> 'full_name', ''), v_phone, v_email, 'HisabNexa User');

    IF v_is_admin_setup AND v_email IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM public.profiles WHERE system_role = 'super_admin'
    ) THEN
        v_role := 'super_admin';
        v_name := COALESCE(NULLIF(NEW.raw_user_meta_data ->> 'full_name', ''), 'Super Admin');
    END IF;

    INSERT INTO public.profiles (id, full_name, email, mobile_number, system_role)
    VALUES (NEW.id, v_name, v_email, v_phone, v_role)
    ON CONFLICT (id) DO UPDATE
        SET email = COALESCE(public.profiles.email, EXCLUDED.email),
            mobile_number = COALESCE(NULLIF(public.profiles.mobile_number, ''), EXCLUDED.mobile_number);

    IF v_role = 'super_admin' THEN
        INSERT INTO public.admin_audit_logs (admin_id, action, details)
        VALUES (NEW.id, 'INITIALIZE_SUPER_ADMIN', jsonb_build_object('email', v_email));
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_auth_users_create_profile ON auth.users;
CREATE TRIGGER trg_auth_users_create_profile
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_auth_user_profile();

-- Safe boolean-only check whether Super Admin has already been set up (exposes zero PII)
CREATE OR REPLACE FUNCTION public.is_super_admin_initialized()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE system_role = 'super_admin'
    );
$$;

GRANT EXECUTE ON FUNCTION public.is_super_admin_initialized() TO anon, authenticated;

-- Safe uniqueness check RPC (returns boolean only; never exposes user PII)
CREATE OR REPLACE FUNCTION public.check_phone_available(p_phone TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_norm TEXT := public.normalize_phone(p_phone);
BEGIN
    IF v_norm IS NULL OR BTRIM(v_norm) = '' THEN
        RETURN FALSE;
    END IF;
    RETURN NOT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE public.normalize_phone(mobile_number) = v_norm
    );
END;
$$;

GRANT EXECUTE ON FUNCTION public.check_phone_available(TEXT) TO anon, authenticated;

-- Backfill existing accounts safely so existing users can sign in with phone + password
UPDATE public.profiles
SET mobile_number = public.normalize_phone(mobile_number)
WHERE mobile_number IS NOT NULL AND BTRIM(mobile_number) <> '';

DO $$
BEGIN
    UPDATE auth.users u
    SET phone = p.mobile_number,
        phone_confirmed_at = COALESCE(u.phone_confirmed_at, NOW())
    FROM public.profiles p
    WHERE u.id = p.id
      AND p.mobile_number IS NOT NULL
      AND BTRIM(p.mobile_number) <> ''
      AND (u.phone IS NULL OR u.phone = '')
      AND NOT EXISTS (
          SELECT 1 FROM auth.users u2
          WHERE u2.phone = p.mobile_number AND u2.id <> u.id
      );
EXCEPTION WHEN insufficient_privilege THEN
    NULL;
END $$;

-- ----------------------------------------------------------------------------
-- 2. APP & PAYMENT SETTINGS (CONFIGURED BY SUPER ADMIN)
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.app_settings (
    id INT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    app_name TEXT NOT NULL DEFAULT 'HisabNexa',
    app_tagline TEXT NOT NULL DEFAULT 'Smart Business Manager',
    app_logo_url TEXT,
    app_theme TEXT NOT NULL DEFAULT 'deep_blue',
    subscription_price NUMERIC(12, 2) NOT NULL DEFAULT 1000.00 CHECK (subscription_price > 0),
    subscription_duration_months INT NOT NULL DEFAULT 12 CHECK (subscription_duration_months > 0),
    bkash_number TEXT NOT NULL DEFAULT '',
    nagad_number TEXT NOT NULL DEFAULT '',
    rocket_number TEXT NOT NULL DEFAULT '',
    payment_instructions TEXT NOT NULL DEFAULT 'Send subscription fee via bKash, Nagad, or Rocket and submit your Transaction ID for Super Admin verification.',
    notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by UUID REFERENCES public.profiles(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO public.app_settings (id) VALUES (1) ON CONFLICT (id) DO NOTHING;

-- ----------------------------------------------------------------------------
-- 3. BUSINESSES & ISOLATED MEMBERSHIPS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.businesses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    name TEXT NOT NULL,
    phone TEXT NOT NULL,
    address TEXT NOT NULL DEFAULT '',
    logo_url TEXT,
    subscription_status TEXT NOT NULL DEFAULT 'pending'
        CHECK (subscription_status IN ('pending', 'processing', 'active', 'rejected', 'expired', 'suspended')),
    subscription_start_at TIMESTAMPTZ,
    subscription_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.business_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role_id TEXT NOT NULL REFERENCES public.roles(id),
    staff_name TEXT NOT NULL DEFAULT '',
    staff_phone TEXT NOT NULL DEFAULT '',
    custom_permissions JSONB NOT NULL DEFAULT '{}'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, user_id)
);

ALTER TABLE public.business_members ADD COLUMN IF NOT EXISTS staff_name TEXT NOT NULL DEFAULT '';
ALTER TABLE public.business_members ADD COLUMN IF NOT EXISTS staff_phone TEXT NOT NULL DEFAULT '';

CREATE TABLE IF NOT EXISTS public.business_settings (
    business_id UUID PRIMARY KEY REFERENCES public.businesses(id) ON DELETE CASCADE,
    default_vat_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    invoice_prefix TEXT NOT NULL DEFAULT 'INV',
    purchase_prefix TEXT NOT NULL DEFAULT 'PUR',
    invoice_footer_note TEXT NOT NULL DEFAULT 'Thank you for doing business with us!',
    allow_negative_stock BOOLEAN NOT NULL DEFAULT FALSE,
    thermal_paper_width_mm INT NOT NULL DEFAULT 80 CHECK (thermal_paper_width_mm IN (58, 80)),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 4. CUSTOMERS, SUPPLIERS & LEDGERS (DIGITAL KHATA)
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.customers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    phone TEXT NOT NULL DEFAULT '',
    email TEXT DEFAULT '',
    address TEXT DEFAULT '',
    opening_balance NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    current_due NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    notes TEXT DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.suppliers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    phone TEXT NOT NULL DEFAULT '',
    email TEXT DEFAULT '',
    address TEXT DEFAULT '',
    company_name TEXT DEFAULT '',
    opening_balance NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    current_due NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    notes TEXT DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.customer_ledgers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    customer_id UUID NOT NULL REFERENCES public.customers(id) ON DELETE CASCADE,
    entry_type TEXT NOT NULL CHECK (entry_type IN ('opening', 'sale', 'payment', 'return', 'adjustment')),
    reference_id UUID,
    reference_no TEXT,
    debit_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    credit_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    balance_after NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    note TEXT DEFAULT '',
    created_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.supplier_ledgers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    supplier_id UUID NOT NULL REFERENCES public.suppliers(id) ON DELETE CASCADE,
    entry_type TEXT NOT NULL CHECK (entry_type IN ('opening', 'purchase', 'payment', 'return', 'adjustment')),
    reference_id UUID,
    reference_no TEXT,
    debit_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    credit_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    balance_after NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    note TEXT DEFAULT '',
    created_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 5. PRODUCTS, CATEGORIES, INVENTORY & STOCK MOVEMENTS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.product_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    description TEXT DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, name)
);

CREATE TABLE IF NOT EXISTS public.products (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    category_id UUID REFERENCES public.product_categories(id) ON DELETE SET NULL,
    category_name TEXT NOT NULL DEFAULT 'General',
    name TEXT NOT NULL,
    description TEXT DEFAULT '',
    image_url TEXT,
    sku TEXT NOT NULL,
    barcode TEXT DEFAULT '',
    qr_code TEXT DEFAULT '',
    purchase_price NUMERIC(14, 2) NOT NULL DEFAULT 0.00 CHECK (purchase_price >= 0),
    selling_price NUMERIC(14, 2) NOT NULL DEFAULT 0.00 CHECK (selling_price >= 0),
    stock_quantity NUMERIC(14, 3) NOT NULL DEFAULT 0.000,
    unit TEXT NOT NULL DEFAULT 'Pcs',
    min_stock NUMERIC(14, 3) NOT NULL DEFAULT 5.000,
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'inactive')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, sku)
);

CREATE TABLE IF NOT EXISTS public.inventory (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    product_id UUID NOT NULL UNIQUE REFERENCES public.products(id) ON DELETE CASCADE,
    quantity_on_hand NUMERIC(14, 3) NOT NULL DEFAULT 0.000,
    damaged_quantity NUMERIC(14, 3) NOT NULL DEFAULT 0.000,
    last_restocked_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.stock_movements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE CASCADE,
    movement_type TEXT NOT NULL CHECK (movement_type IN ('stock_in', 'stock_out', 'sale', 'purchase', 'sale_return', 'purchase_return', 'damaged', 'adjustment')),
    quantity_delta NUMERIC(14, 3) NOT NULL,
    stock_after NUMERIC(14, 3) NOT NULL,
    reference_id UUID,
    note TEXT DEFAULT '',
    created_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 6. SALES, PURCHASES, INVOICES, RETURNS, PAYMENTS, EXPENSES, INCOME
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.sales (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    customer_id UUID REFERENCES public.customers(id) ON DELETE SET NULL,
    customer_name TEXT NOT NULL DEFAULT 'Walk-in Customer',
    customer_phone TEXT NOT NULL DEFAULT '',
    invoice_number TEXT NOT NULL,
    subtotal NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    item_discount_total NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    overall_discount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    vat_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    vat_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    grand_total NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    paid_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    due_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    cost_of_goods_sold NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    total_profit NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'bank', 'bkash', 'nagad', 'rocket', 'mixed')),
    status TEXT NOT NULL DEFAULT 'completed' CHECK (status IN ('completed', 'returned', 'partial_return')),
    notes TEXT DEFAULT '',
    sold_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, invoice_number)
);

CREATE TABLE IF NOT EXISTS public.sale_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    sale_id UUID NOT NULL REFERENCES public.sales(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE RESTRICT,
    product_name TEXT NOT NULL,
    sku TEXT NOT NULL DEFAULT '',
    quantity NUMERIC(14, 3) NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(14, 2) NOT NULL CHECK (unit_price >= 0),
    discount_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00 CHECK (discount_amount >= 0),
    line_total NUMERIC(14, 2) NOT NULL,
    unit_cost_snapshot NUMERIC(14, 2) NOT NULL DEFAULT 0.00
);

CREATE TABLE IF NOT EXISTS public.purchases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    supplier_id UUID REFERENCES public.suppliers(id) ON DELETE SET NULL,
    supplier_name TEXT NOT NULL DEFAULT 'General Supplier',
    supplier_phone TEXT NOT NULL DEFAULT '',
    purchase_number TEXT NOT NULL,
    subtotal NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    grand_total NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    paid_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    due_amount NUMERIC(14, 2) NOT NULL DEFAULT 0.00,
    payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'bank', 'bkash', 'nagad', 'rocket', 'mixed')),
    status TEXT NOT NULL DEFAULT 'completed' CHECK (status IN ('completed', 'returned', 'partial_return')),
    notes TEXT DEFAULT '',
    purchased_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (business_id, purchase_number)
);

CREATE TABLE IF NOT EXISTS public.purchase_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    purchase_id UUID NOT NULL REFERENCES public.purchases(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE RESTRICT,
    product_name TEXT NOT NULL,
    quantity NUMERIC(14, 3) NOT NULL CHECK (quantity > 0),
    purchase_price NUMERIC(14, 2) NOT NULL CHECK (purchase_price >= 0),
    line_total NUMERIC(14, 2) NOT NULL
);

CREATE TABLE IF NOT EXISTS public.invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    sale_id UUID NOT NULL UNIQUE REFERENCES public.sales(id) ON DELETE CASCADE,
    invoice_number TEXT NOT NULL,
    business_name TEXT NOT NULL,
    business_address TEXT NOT NULL DEFAULT '',
    business_phone TEXT NOT NULL DEFAULT '',
    business_logo_url TEXT,
    customer_name TEXT NOT NULL,
    customer_phone TEXT NOT NULL DEFAULT '',
    items_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    subtotal NUMERIC(14, 2) NOT NULL,
    discount_total NUMERIC(14, 2) NOT NULL,
    vat_amount NUMERIC(14, 2) NOT NULL,
    grand_total NUMERIC(14, 2) NOT NULL,
    paid_amount NUMERIC(14, 2) NOT NULL,
    due_amount NUMERIC(14, 2) NOT NULL,
    payment_method TEXT NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.sales_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    sale_id UUID NOT NULL REFERENCES public.sales(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE RESTRICT,
    return_number TEXT NOT NULL,
    quantity NUMERIC(14, 3) NOT NULL CHECK (quantity > 0),
    refund_amount NUMERIC(14, 2) NOT NULL CHECK (refund_amount >= 0),
    reason TEXT DEFAULT '',
    processed_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.purchase_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    purchase_id UUID NOT NULL REFERENCES public.purchases(id) ON DELETE CASCADE,
    product_id UUID NOT NULL REFERENCES public.products(id) ON DELETE RESTRICT,
    return_number TEXT NOT NULL,
    quantity NUMERIC(14, 3) NOT NULL CHECK (quantity > 0),
    refund_amount NUMERIC(14, 2) NOT NULL CHECK (refund_amount >= 0),
    reason TEXT DEFAULT '',
    processed_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.expenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    category TEXT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    expense_date DATE NOT NULL DEFAULT CURRENT_DATE,
    payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'bank', 'bkash', 'nagad', 'rocket')),
    description TEXT DEFAULT '',
    created_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.income (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    category TEXT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    income_date DATE NOT NULL DEFAULT CURRENT_DATE,
    payment_method TEXT NOT NULL DEFAULT 'cash' CHECK (payment_method IN ('cash', 'bank', 'bkash', 'nagad', 'rocket')),
    description TEXT DEFAULT '',
    created_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    party_type TEXT NOT NULL CHECK (party_type IN ('customer', 'supplier')),
    customer_id UUID REFERENCES public.customers(id) ON DELETE SET NULL,
    supplier_id UUID REFERENCES public.suppliers(id) ON DELETE SET NULL,
    party_name TEXT NOT NULL,
    direction TEXT NOT NULL CHECK (direction IN ('in', 'out')),
    amount NUMERIC(14, 2) NOT NULL CHECK (amount > 0),
    payment_method TEXT NOT NULL CHECK (payment_method IN ('cash', 'bank', 'bkash', 'nagad', 'rocket')),
    receipt_number TEXT NOT NULL,
    reference_note TEXT DEFAULT '',
    created_by UUID REFERENCES public.profiles(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 7. SUBSCRIPTIONS, PAYMENTS, NOTIFICATIONS & SUPER ADMIN AUDIT LOGS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL CHECK (status IN ('pending', 'processing', 'active', 'rejected', 'expired', 'suspended')),
    plan_price NUMERIC(12, 2) NOT NULL DEFAULT 1000.00,
    duration_months INT NOT NULL DEFAULT 12,
    start_date TIMESTAMPTZ,
    expiry_date TIMESTAMPTZ,
    approved_by UUID REFERENCES public.profiles(id),
    approved_at TIMESTAMPTZ,
    notes TEXT DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.subscription_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    request_type TEXT NOT NULL DEFAULT 'new' CHECK (request_type IN ('new', 'renewal')),
    amount NUMERIC(12, 2) NOT NULL DEFAULT 1000.00,
    payment_method TEXT NOT NULL CHECK (payment_method IN ('bkash', 'nagad', 'rocket')),
    sender_number TEXT NOT NULL,
    transaction_id TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'processing', 'approved', 'rejected')),
    rejection_reason TEXT DEFAULT '',
    reviewed_by UUID REFERENCES public.profiles(id),
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (payment_method, transaction_id)
);

CREATE TABLE IF NOT EXISTS public.payment_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subscription_request_id UUID NOT NULL REFERENCES public.subscription_requests(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES public.businesses(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    method TEXT NOT NULL CHECK (method IN ('bkash', 'nagad', 'rocket')),
    sender_phone TEXT NOT NULL,
    trx_id TEXT NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    status TEXT NOT NULL DEFAULT 'submitted' CHECK (status IN ('submitted', 'verified', 'rejected')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    business_id UUID REFERENCES public.businesses(id) ON DELETE CASCADE,
    user_id UUID REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL,
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id UUID NOT NULL REFERENCES public.profiles(id),
    action TEXT NOT NULL,
    target_business_id UUID REFERENCES public.businesses(id) ON DELETE SET NULL,
    target_user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ----------------------------------------------------------------------------
-- 8. INDEXES FOR PERFORMANCE
-- ----------------------------------------------------------------------------

CREATE INDEX IF NOT EXISTS idx_business_members_user ON public.business_members(user_id);
CREATE INDEX IF NOT EXISTS idx_customers_business ON public.customers(business_id);
CREATE INDEX IF NOT EXISTS idx_suppliers_business ON public.suppliers(business_id);
CREATE INDEX IF NOT EXISTS idx_products_business ON public.products(business_id);
CREATE INDEX IF NOT EXISTS idx_products_barcode ON public.products(business_id, barcode);
CREATE INDEX IF NOT EXISTS idx_sales_business_date ON public.sales(business_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_purchases_business_date ON public.purchases(business_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_expenses_business_date ON public.expenses(business_id, expense_date DESC);
CREATE INDEX IF NOT EXISTS idx_income_business_date ON public.income(business_id, income_date DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_user ON public.notifications(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sub_requests_status ON public.subscription_requests(status, created_at DESC);

-- ----------------------------------------------------------------------------
-- 9. SECURITY HELPER FUNCTIONS
-- ----------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION public.is_super_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = auth.uid() AND system_role = 'super_admin' AND is_suspended = FALSE
    );
$$;

CREATE OR REPLACE FUNCTION public.is_business_member(p_business_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.business_members
        WHERE business_id = p_business_id AND user_id = auth.uid() AND is_active = TRUE
    );
$$;

CREATE OR REPLACE FUNCTION public.is_business_active(p_business_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.businesses
        WHERE id = p_business_id
          AND subscription_status = 'active'
          AND (subscription_expires_at IS NULL OR subscription_expires_at > NOW())
    );
$$;

CREATE OR REPLACE FUNCTION public.get_my_system_role()
RETURNS TEXT
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT system_role FROM public.profiles WHERE id = auth.uid();
$$;

CREATE OR REPLACE FUNCTION public.get_business_subscription_status(p_business_id UUID)
RETURNS TEXT
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT subscription_status FROM public.businesses WHERE id = p_business_id;
$$;

CREATE OR REPLACE FUNCTION public.has_permission(p_business_id UUID, p_perm TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_role TEXT;
    v_custom JSONB;
BEGIN
    SELECT role_id, custom_permissions INTO v_role, v_custom
    FROM public.business_members
    WHERE business_id = p_business_id AND user_id = auth.uid() AND is_active = TRUE;

    IF v_role IS NULL THEN RETURN FALSE; END IF;
    IF v_role = 'business_owner' THEN RETURN TRUE; END IF;

    IF v_custom ? p_perm THEN
        RETURN (v_custom ->> p_perm)::BOOLEAN;
    END IF;

    IF v_role = 'manager' THEN
        RETURN p_perm IN ('view_purchase_price', 'view_profit', 'edit_sale_price', 'manage_purchases', 'manage_inventory', 'view_financial_reports');
    ELSIF v_role = 'accountant' THEN
        RETURN p_perm IN ('view_purchase_price', 'view_profit', 'view_financial_reports');
    ELSIF v_role = 'sales_staff' THEN
        RETURN FALSE;
    END IF;

    RETURN FALSE;
END;
$$;

-- ----------------------------------------------------------------------------
-- 10. ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------

ALTER TABLE public.roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.permissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.businesses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.business_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.business_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.app_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.suppliers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_ledgers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.supplier_ledgers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.product_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.inventory ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stock_movements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sales ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sale_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.purchases ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.purchase_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.invoices ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sales_returns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.purchase_returns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.expenses ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.income ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscriptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.subscription_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payment_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

-- Reference lookup tables (read-only)
DROP POLICY IF EXISTS roles_read ON public.roles;
CREATE POLICY roles_read ON public.roles FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS permissions_read ON public.permissions;
CREATE POLICY permissions_read ON public.permissions FOR SELECT USING (TRUE);

-- Profiles
DROP POLICY IF EXISTS profiles_select ON public.profiles;
CREATE POLICY profiles_select ON public.profiles FOR SELECT
    USING (id = auth.uid() OR public.is_super_admin());
DROP POLICY IF EXISTS profiles_insert ON public.profiles;
CREATE POLICY profiles_insert ON public.profiles FOR INSERT
    WITH CHECK (id = auth.uid() AND system_role = 'business_owner');
DROP POLICY IF EXISTS profiles_update ON public.profiles;
CREATE POLICY profiles_update ON public.profiles FOR UPDATE
    USING (id = auth.uid())
    WITH CHECK (id = auth.uid() AND system_role = public.get_my_system_role());

-- App Settings (public read for payment instructions, super_admin write)
DROP POLICY IF EXISTS app_settings_read ON public.app_settings;
CREATE POLICY app_settings_read ON public.app_settings FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS app_settings_write ON public.app_settings;
CREATE POLICY app_settings_write ON public.app_settings FOR ALL USING (public.is_super_admin());

-- Businesses
DROP POLICY IF EXISTS businesses_select ON public.businesses;
CREATE POLICY businesses_select ON public.businesses FOR SELECT
    USING (public.is_business_member(id) OR owner_id = auth.uid() OR public.is_super_admin());
DROP POLICY IF EXISTS businesses_insert ON public.businesses;
CREATE POLICY businesses_insert ON public.businesses FOR INSERT
    WITH CHECK (owner_id = auth.uid());
DROP POLICY IF EXISTS businesses_update ON public.businesses;
CREATE POLICY businesses_update ON public.businesses FOR UPDATE
    USING ((owner_id = auth.uid() OR public.has_permission(id, 'manage_business_settings')) AND public.is_business_active(id))
    WITH CHECK (subscription_status = public.get_business_subscription_status(id));

-- Business Members & Settings
DROP POLICY IF EXISTS bm_select ON public.business_members;
CREATE POLICY bm_select ON public.business_members FOR SELECT
    USING (public.is_business_member(business_id) OR public.is_super_admin());
DROP POLICY IF EXISTS bm_manage ON public.business_members;
CREATE POLICY bm_manage ON public.business_members FOR ALL
    USING (public.has_permission(business_id, 'manage_staff'));
DROP POLICY IF EXISTS bs_select ON public.business_settings;
CREATE POLICY bs_select ON public.business_settings FOR SELECT
    USING (public.is_business_member(business_id));
DROP POLICY IF EXISTS bs_update ON public.business_settings;
CREATE POLICY bs_update ON public.business_settings FOR ALL
    USING (public.has_permission(business_id, 'manage_business_settings'));

-- Business-scoped tables (gated by membership + active subscription for writes)
DROP POLICY IF EXISTS customers_all ON public.customers;
CREATE POLICY customers_all ON public.customers FOR ALL
    USING (public.is_business_member(business_id))
    WITH CHECK (public.is_business_member(business_id) AND public.is_business_active(business_id));

DROP POLICY IF EXISTS suppliers_all ON public.suppliers;
CREATE POLICY suppliers_all ON public.suppliers FOR ALL
    USING (public.is_business_member(business_id))
    WITH CHECK (public.is_business_member(business_id) AND public.is_business_active(business_id));

DROP POLICY IF EXISTS customer_ledgers_select ON public.customer_ledgers;
CREATE POLICY customer_ledgers_select ON public.customer_ledgers FOR SELECT
    USING (public.is_business_member(business_id));

DROP POLICY IF EXISTS supplier_ledgers_select ON public.supplier_ledgers;
CREATE POLICY supplier_ledgers_select ON public.supplier_ledgers FOR SELECT
    USING (public.is_business_member(business_id));

DROP POLICY IF EXISTS categories_all ON public.product_categories;
CREATE POLICY categories_all ON public.product_categories FOR ALL
    USING (public.is_business_member(business_id))
    WITH CHECK (public.is_business_member(business_id) AND public.is_business_active(business_id));

-- Products: members can read/insert/update if authorized; purchase price protected via get_products_secure RPC
DROP POLICY IF EXISTS products_select ON public.products;
CREATE POLICY products_select ON public.products FOR SELECT
    USING (public.is_business_member(business_id));
DROP POLICY IF EXISTS products_write ON public.products;
CREATE POLICY products_write ON public.products FOR ALL
    USING (public.is_business_member(business_id) AND public.is_business_active(business_id));

DROP POLICY IF EXISTS inventory_select ON public.inventory;
CREATE POLICY inventory_select ON public.inventory FOR SELECT
    USING (public.is_business_member(business_id));
DROP POLICY IF EXISTS stock_movements_select ON public.stock_movements;
CREATE POLICY stock_movements_select ON public.stock_movements FOR SELECT
    USING (public.is_business_member(business_id));

DROP POLICY IF EXISTS sales_select ON public.sales;
CREATE POLICY sales_select ON public.sales FOR SELECT
    USING (public.is_business_member(business_id));
DROP POLICY IF EXISTS sale_items_select ON public.sale_items;
CREATE POLICY sale_items_select ON public.sale_items FOR SELECT
    USING (public.is_business_member(business_id));

DROP POLICY IF EXISTS purchases_select ON public.purchases;
CREATE POLICY purchases_select ON public.purchases FOR SELECT
    USING (public.has_permission(business_id, 'manage_purchases'));
DROP POLICY IF EXISTS purchase_items_select ON public.purchase_items;
CREATE POLICY purchase_items_select ON public.purchase_items FOR SELECT
    USING (public.has_permission(business_id, 'manage_purchases'));

DROP POLICY IF EXISTS invoices_select ON public.invoices;
CREATE POLICY invoices_select ON public.invoices FOR SELECT
    USING (public.is_business_member(business_id));

DROP POLICY IF EXISTS sales_returns_select ON public.sales_returns;
CREATE POLICY sales_returns_select ON public.sales_returns FOR SELECT
    USING (public.is_business_member(business_id));
DROP POLICY IF EXISTS purchase_returns_select ON public.purchase_returns;
CREATE POLICY purchase_returns_select ON public.purchase_returns FOR SELECT
    USING (public.has_permission(business_id, 'manage_purchases'));

DROP POLICY IF EXISTS expenses_all ON public.expenses;
CREATE POLICY expenses_all ON public.expenses FOR ALL
    USING (public.is_business_member(business_id))
    WITH CHECK (public.is_business_member(business_id) AND public.is_business_active(business_id));

DROP POLICY IF EXISTS income_all ON public.income;
CREATE POLICY income_all ON public.income FOR ALL
    USING (public.is_business_member(business_id))
    WITH CHECK (public.is_business_member(business_id) AND public.is_business_active(business_id));

DROP POLICY IF EXISTS payments_select ON public.payments;
CREATE POLICY payments_select ON public.payments FOR SELECT
    USING (public.is_business_member(business_id));

DROP POLICY IF EXISTS subscriptions_select ON public.subscriptions;
CREATE POLICY subscriptions_select ON public.subscriptions FOR SELECT
    USING (user_id = auth.uid() OR public.is_business_member(business_id) OR public.is_super_admin());

DROP POLICY IF EXISTS sub_requests_select ON public.subscription_requests;
CREATE POLICY sub_requests_select ON public.subscription_requests FOR SELECT
    USING (user_id = auth.uid() OR public.is_super_admin());
DROP POLICY IF EXISTS sub_requests_insert ON public.subscription_requests;
CREATE POLICY sub_requests_insert ON public.subscription_requests FOR INSERT
    WITH CHECK (user_id = auth.uid());

DROP POLICY IF EXISTS pay_requests_select ON public.payment_requests;
CREATE POLICY pay_requests_select ON public.payment_requests FOR SELECT
    USING (user_id = auth.uid() OR public.is_super_admin());

DROP POLICY IF EXISTS notifications_select ON public.notifications;
CREATE POLICY notifications_select ON public.notifications FOR SELECT
    USING (user_id = auth.uid() OR public.is_business_member(business_id) OR public.is_super_admin());
DROP POLICY IF EXISTS notifications_update ON public.notifications;
CREATE POLICY notifications_update ON public.notifications FOR UPDATE
    USING (user_id = auth.uid() OR public.is_business_member(business_id));

DROP POLICY IF EXISTS audit_logs_select ON public.admin_audit_logs;
CREATE POLICY audit_logs_select ON public.admin_audit_logs FOR SELECT
    USING (public.is_super_admin());

-- ----------------------------------------------------------------------------
-- 11. ATOMIC RPC FUNCTIONS (SERVER-SIDE BUSINESS LOGIC & SECURITY)
-- ----------------------------------------------------------------------------

-- A. One-time Super Admin Bootstrap (fails if any Super Admin already exists)
CREATE OR REPLACE FUNCTION public.bootstrap_super_admin(p_full_name TEXT, p_mobile TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, auth
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_phone TEXT;
    v_email TEXT;
    v_meta_admin TEXT;
    v_existing_admin UUID;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

    SELECT id INTO v_existing_admin FROM public.profiles WHERE system_role = 'super_admin' LIMIT 1;
    IF v_existing_admin IS NOT NULL THEN
        IF v_existing_admin = v_uid THEN
            RETURN jsonb_build_object('status', 'ok', 'role', 'super_admin');
        END IF;
        RAISE EXCEPTION 'Super Admin already initialized. Repeated bootstrap is forbidden.';
    END IF;

    SELECT email, raw_user_meta_data ->> 'admin_setup'
    INTO v_email, v_meta_admin
    FROM auth.users WHERE id = v_uid;

    IF COALESCE(v_meta_admin, '') <> 'true' OR v_email IS NULL OR v_email LIKE '%@phone.hisabnexa.local' THEN
        RAISE EXCEPTION 'Unauthorized: Super Admin can only be created via first-time Admin Setup.';
    END IF;

    v_phone := COALESCE(
        public.normalize_phone(NULLIF(p_mobile, '')),
        (SELECT public.normalize_phone(mobile_number) FROM public.profiles WHERE id = v_uid)
    );

    INSERT INTO public.profiles (id, full_name, email, mobile_number, system_role)
    VALUES (v_uid, COALESCE(NULLIF(BTRIM(p_full_name), ''), 'Super Admin'), LOWER(BTRIM(v_email)), v_phone, 'super_admin')
    ON CONFLICT (id) DO UPDATE SET
        system_role = 'super_admin',
        email = COALESCE(public.profiles.email, LOWER(BTRIM(v_email))),
        full_name = COALESCE(NULLIF(BTRIM(p_full_name), ''), public.profiles.full_name),
        mobile_number = COALESCE(v_phone, public.profiles.mobile_number);

    INSERT INTO public.admin_audit_logs (admin_id, action, details)
    VALUES (v_uid, 'BOOTSTRAP_SUPER_ADMIN', jsonb_build_object('email', LOWER(BTRIM(v_email))));

    RETURN jsonb_build_object('status', 'ok', 'role', 'super_admin');
END;
$$;

-- B. Register Business for Owner (Subscription starts as Pending)
CREATE OR REPLACE FUNCTION public.register_business_with_owner(
    p_business_name TEXT,
    p_phone TEXT,
    p_address TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_biz_id UUID;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

    INSERT INTO public.businesses (owner_id, name, phone, address, subscription_status)
    VALUES (v_uid, p_business_name, p_phone, p_address, 'pending')
    RETURNING id INTO v_biz_id;

    INSERT INTO public.business_members (business_id, user_id, role_id)
    VALUES (v_biz_id, v_uid, 'business_owner');

    INSERT INTO public.business_settings (business_id) VALUES (v_biz_id);

    INSERT INTO public.subscriptions (business_id, user_id, status, plan_price, duration_months)
    SELECT v_biz_id, v_uid, 'pending', subscription_price, subscription_duration_months
    FROM public.app_settings WHERE id = 1;

    INSERT INTO public.notifications (business_id, user_id, type, title, message)
    VALUES (v_biz_id, v_uid, 'subscription_pending', 'Subscription Pending',
        'Your HisabNexa business profile is created. Please complete payment for 12-month activation.');

    RETURN jsonb_build_object('business_id', v_biz_id, 'subscription_status', 'pending');
END;
$$;

-- C. Secure Product Fetch (hides purchase_price from Sales Staff)
CREATE OR REPLACE FUNCTION public.get_products_secure(p_business_id UUID)
RETURNS TABLE (
    id UUID,
    business_id UUID,
    category_name TEXT,
    name TEXT,
    description TEXT,
    image_url TEXT,
    sku TEXT,
    barcode TEXT,
    qr_code TEXT,
    purchase_price NUMERIC,
    selling_price NUMERIC,
    stock_quantity NUMERIC,
    unit TEXT,
    min_stock NUMERIC,
    status TEXT,
    can_view_purchase_price BOOLEAN
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_can_see BOOLEAN;
BEGIN
    IF NOT public.is_business_member(p_business_id) THEN
        RAISE EXCEPTION 'Unauthorized business access';
    END IF;
    v_can_see := public.has_permission(p_business_id, 'view_purchase_price');

    RETURN QUERY
    SELECT
        p.id, p.business_id, p.category_name, p.name, p.description, p.image_url,
        p.sku, p.barcode, p.qr_code,
        CASE WHEN v_can_see THEN p.purchase_price ELSE NULL END AS purchase_price,
        p.selling_price, p.stock_quantity, p.unit, p.min_stock, p.status,
        v_can_see AS can_view_purchase_price
    FROM public.products p
    WHERE p.business_id = p_business_id
    ORDER BY p.name ASC;
END;
$$;

-- D. Atomic POS Sale (server-side calculation, stock decrement, invoice generation, ledger update)
DROP FUNCTION IF EXISTS public.create_sale_atomic(UUID, UUID, TEXT, TEXT, JSONB, NUMERIC, NUMERIC, NUMERIC, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.create_sale_atomic(
    p_business_id UUID,
    p_customer_id UUID DEFAULT NULL,
    p_customer_name TEXT DEFAULT 'Walk-in Customer',
    p_customer_phone TEXT DEFAULT '',
    p_items JSONB DEFAULT '[]'::jsonb,
    p_overall_discount NUMERIC DEFAULT 0,
    p_vat_percent NUMERIC DEFAULT 0,
    p_paid_amount NUMERIC DEFAULT 0,
    p_payment_method TEXT DEFAULT 'cash',
    p_notes TEXT DEFAULT '',
    p_sale_date TIMESTAMPTZ DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_sale_id UUID;
    v_inv_no TEXT;
    v_biz RECORD;
    v_item JSONB;
    v_prod RECORD;
    v_qty NUMERIC;
    v_unit_price NUMERIC;
    v_item_disc NUMERIC;
    v_line_total NUMERIC;
    v_subtotal NUMERIC := 0;
    v_item_disc_total NUMERIC := 0;
    v_cogs NUMERIC := 0;
    v_vat_amount NUMERIC := 0;
    v_grand_total NUMERIC := 0;
    v_due NUMERIC := 0;
    v_profit NUMERIC := 0;
    v_can_edit_price BOOLEAN;
    v_allow_neg BOOLEAN;
    v_new_stock NUMERIC;
    v_items_snapshot JSONB := '[]'::jsonb;
    v_cust_due NUMERIC;
BEGIN
    IF NOT public.is_business_member(p_business_id) THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    IF NOT public.is_business_active(p_business_id) THEN RAISE EXCEPTION 'Subscription is not active'; END IF;

    SELECT * INTO v_biz FROM public.businesses WHERE id = p_business_id;
    SELECT allow_negative_stock INTO v_allow_neg FROM public.business_settings WHERE business_id = p_business_id;
    v_can_edit_price := public.has_permission(p_business_id, 'edit_sale_price');
    v_inv_no := 'HN-' || TO_CHAR(NOW(), 'YYMMDD') || '-' || UPPER(SUBSTRING(REPLACE(gen_random_uuid()::TEXT, '-', ''), 1, 5));

    -- First validate & compute totals
    FOR v_item IN SELECT * FROM jsonb_array_elements(p_items) LOOP
        SELECT * INTO v_prod FROM public.products
        WHERE id = (v_item ->> 'product_id')::UUID AND business_id = p_business_id FOR UPDATE;
        IF v_prod IS NULL THEN RAISE EXCEPTION 'Product not found'; END IF;

        v_qty := COALESCE((v_item ->> 'quantity')::NUMERIC, 0);
        IF v_qty <= 0 THEN RAISE EXCEPTION 'Quantity must be positive'; END IF;

        IF NOT COALESCE(v_allow_neg, FALSE) AND v_prod.stock_quantity < v_qty THEN
            RAISE EXCEPTION 'Insufficient stock for %', v_prod.name;
        END IF;

        v_unit_price := CASE
            WHEN v_can_edit_price AND (v_item ? 'unit_price') THEN COALESCE((v_item ->> 'unit_price')::NUMERIC, v_prod.selling_price, 0)
            ELSE COALESCE(v_prod.selling_price, 0)
        END;
        v_item_disc := COALESCE((v_item ->> 'discount_amount')::NUMERIC, 0);
        v_line_total := GREATEST(0, (v_qty * v_unit_price) - v_item_disc);

        v_subtotal := v_subtotal + (v_qty * v_unit_price);
        v_item_disc_total := v_item_disc_total + v_item_disc;
        v_cogs := v_cogs + (v_qty * COALESCE(v_prod.purchase_price, 0));
    END LOOP;

    v_vat_amount := ROUND(GREATEST(0, v_subtotal - v_item_disc_total - COALESCE(p_overall_discount, 0)) * (COALESCE(p_vat_percent, 0) / 100.0), 2);
    v_grand_total := GREATEST(0, v_subtotal - v_item_disc_total - COALESCE(p_overall_discount, 0) + v_vat_amount);
    v_due := GREATEST(0, v_grand_total - COALESCE(p_paid_amount, 0));
    v_profit := (v_grand_total - v_vat_amount) - v_cogs;

    INSERT INTO public.sales (
        business_id, customer_id, customer_name, customer_phone, invoice_number,
        subtotal, item_discount_total, overall_discount, vat_percent, vat_amount,
        grand_total, paid_amount, due_amount, cost_of_goods_sold, total_profit,
        payment_method, notes, sold_by, created_at
    ) VALUES (
        p_business_id, p_customer_id, COALESCE(NULLIF(p_customer_name, ''), 'Walk-in Customer'), COALESCE(p_customer_phone, ''), v_inv_no,
        v_subtotal, v_item_disc_total, COALESCE(p_overall_discount, 0), COALESCE(p_vat_percent, 0), v_vat_amount,
        v_grand_total, COALESCE(p_paid_amount, 0), v_due, v_cogs, v_profit,
        COALESCE(p_payment_method, 'cash'), COALESCE(p_notes, ''), v_uid, COALESCE(p_sale_date, NOW())
    ) RETURNING id INTO v_sale_id;

    -- Insert items & update stock
    FOR v_item IN SELECT * FROM jsonb_array_elements(p_items) LOOP
        SELECT * INTO v_prod FROM public.products WHERE id = (v_item ->> 'product_id')::UUID;
        v_qty := COALESCE((v_item ->> 'quantity')::NUMERIC, 0);
        v_unit_price := CASE
            WHEN v_can_edit_price AND (v_item ? 'unit_price') THEN COALESCE((v_item ->> 'unit_price')::NUMERIC, v_prod.selling_price, 0)
            ELSE COALESCE(v_prod.selling_price, 0)
        END;
        v_item_disc := COALESCE((v_item ->> 'discount_amount')::NUMERIC, 0);
        v_line_total := GREATEST(0, (v_qty * v_unit_price) - v_item_disc);
        v_new_stock := v_prod.stock_quantity - v_qty;

        INSERT INTO public.sale_items (
            business_id, sale_id, product_id, product_name, sku, quantity, unit_price, discount_amount, line_total, unit_cost_snapshot
        ) VALUES (
            p_business_id, v_sale_id, v_prod.id, COALESCE(NULLIF(BTRIM(v_item ->> 'custom_name'), ''), v_prod.name), COALESCE(v_prod.sku, ''), v_qty, v_unit_price, v_item_disc, v_line_total, COALESCE(v_prod.purchase_price, 0)
        );

        UPDATE public.products SET stock_quantity = v_new_stock, updated_at = NOW() WHERE id = v_prod.id;
        INSERT INTO public.inventory (business_id, product_id, quantity_on_hand)
        VALUES (p_business_id, v_prod.id, v_new_stock)
        ON CONFLICT (product_id) DO UPDATE SET quantity_on_hand = v_new_stock, updated_at = NOW();

        INSERT INTO public.stock_movements (business_id, product_id, movement_type, quantity_delta, stock_after, reference_id, note, created_by)
        VALUES (p_business_id, v_prod.id, 'sale', -v_qty, v_new_stock, v_sale_id, 'Invoice ' || v_inv_no, v_uid);

        IF v_new_stock <= v_prod.min_stock THEN
            INSERT INTO public.notifications (business_id, user_id, type, title, message)
            VALUES (p_business_id, v_biz.owner_id, 'low_stock', 'Low Stock Alert',
                v_prod.name || ' stock is low (' || v_new_stock || ' ' || v_prod.unit || ' left).');
        END IF;

        v_items_snapshot := v_items_snapshot || jsonb_build_object(
            'product_name', COALESCE(NULLIF(BTRIM(v_item ->> 'custom_name'), ''), v_prod.name),
            'quantity', v_qty,
            'unit', COALESCE(v_prod.unit, 'Pcs'),
            'unit_price', v_unit_price,
            'discount', v_item_disc,
            'line_total', v_line_total
        );
    END LOOP;

    -- Customer due & ledger
    IF p_customer_id IS NOT NULL THEN
        UPDATE public.customers SET current_due = current_due + v_due, updated_at = NOW()
        WHERE id = p_customer_id AND business_id = p_business_id
        RETURNING current_due INTO v_cust_due;

        INSERT INTO public.customer_ledgers (business_id, customer_id, entry_type, reference_id, reference_no, debit_amount, credit_amount, balance_after, note, created_by)
        VALUES (p_business_id, p_customer_id, 'sale', v_sale_id, v_inv_no, v_grand_total, COALESCE(p_paid_amount, 0), COALESCE(v_cust_due, 0), 'Sale Invoice ' || v_inv_no, v_uid);
    END IF;

    -- Payment record if paid > 0
    IF COALESCE(p_paid_amount, 0) > 0 THEN
        INSERT INTO public.payments (business_id, party_type, customer_id, party_name, direction, amount, payment_method, receipt_number, reference_note, created_by)
        VALUES (p_business_id, 'customer', p_customer_id, COALESCE(NULLIF(p_customer_name, ''), 'Walk-in Customer'), 'in', p_paid_amount, COALESCE(p_payment_method, 'cash'), 'RCP-' || v_inv_no, 'Sale payment', v_uid);
    END IF;

    -- Auto-generate Invoice (strictly excludes purchase price & profit)
    INSERT INTO public.invoices (
        business_id, sale_id, invoice_number, business_name, business_address, business_phone, business_logo_url,
        customer_name, customer_phone, items_snapshot, subtotal, discount_total, vat_amount, grand_total, paid_amount, due_amount, payment_method, issued_at
    ) VALUES (
        p_business_id, v_sale_id, v_inv_no, v_biz.name, COALESCE(v_biz.address, ''), COALESCE(v_biz.phone, ''), v_biz.logo_url,
        COALESCE(NULLIF(p_customer_name, ''), 'Walk-in Customer'), COALESCE(p_customer_phone, ''), v_items_snapshot,
        v_subtotal, v_item_disc_total + COALESCE(p_overall_discount, 0), v_vat_amount, v_grand_total, COALESCE(p_paid_amount, 0), v_due, COALESCE(p_payment_method, 'cash'), COALESCE(p_sale_date, NOW())
    );

    INSERT INTO public.notifications (business_id, user_id, type, title, message)
    VALUES (p_business_id, v_biz.owner_id, 'new_sale', 'New Sale Completed',
        'Invoice ' || v_inv_no || ' for BDT ' || v_grand_total || ' created.');

    RETURN jsonb_build_object(
        'sale_id', v_sale_id,
        'invoice_number', v_inv_no,
        'grand_total', v_grand_total,
        'paid_amount', COALESCE(p_paid_amount, 0),
        'due_amount', v_due
    );
END;
$$;

-- E. Atomic Purchase (increases stock, updates supplier due & ledger)
CREATE OR REPLACE FUNCTION public.create_purchase_atomic(
    p_business_id UUID,
    p_supplier_id UUID,
    p_supplier_name TEXT,
    p_supplier_phone TEXT,
    p_items JSONB,
    p_discount_amount NUMERIC,
    p_paid_amount NUMERIC,
    p_payment_method TEXT,
    p_notes TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_pur_id UUID;
    v_pur_no TEXT;
    v_item JSONB;
    v_prod RECORD;
    v_qty NUMERIC;
    v_cost NUMERIC;
    v_subtotal NUMERIC := 0;
    v_grand_total NUMERIC := 0;
    v_due NUMERIC := 0;
    v_new_stock NUMERIC;
    v_sup_due NUMERIC;
    v_owner_id UUID;
BEGIN
    IF NOT public.has_permission(p_business_id, 'manage_purchases') THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    IF NOT public.is_business_active(p_business_id) THEN RAISE EXCEPTION 'Subscription inactive'; END IF;

    SELECT owner_id INTO v_owner_id FROM public.businesses WHERE id = p_business_id;
    v_pur_no := 'PUR-' || TO_CHAR(NOW(), 'YYMMDD') || '-' || UPPER(SUBSTRING(REPLACE(gen_random_uuid()::TEXT, '-', ''), 1, 5));

    FOR v_item IN SELECT * FROM jsonb_array_elements(p_items) LOOP
        v_qty := (v_item ->> 'quantity')::NUMERIC;
        v_cost := (v_item ->> 'purchase_price')::NUMERIC;
        v_subtotal := v_subtotal + (v_qty * v_cost);
    END LOOP;

    v_grand_total := GREATEST(0, v_subtotal - COALESCE(p_discount_amount, 0));
    v_due := GREATEST(0, v_grand_total - COALESCE(p_paid_amount, 0));

    INSERT INTO public.purchases (
        business_id, supplier_id, supplier_name, supplier_phone, purchase_number,
        subtotal, discount_amount, grand_total, paid_amount, due_amount, payment_method, notes, purchased_by
    ) VALUES (
        p_business_id, p_supplier_id, COALESCE(NULLIF(p_supplier_name, ''), 'General Supplier'), COALESCE(p_supplier_phone, ''), v_pur_no,
        v_subtotal, COALESCE(p_discount_amount, 0), v_grand_total, COALESCE(p_paid_amount, 0), v_due, COALESCE(p_payment_method, 'cash'), COALESCE(p_notes, ''), v_uid
    ) RETURNING id INTO v_pur_id;

    FOR v_item IN SELECT * FROM jsonb_array_elements(p_items) LOOP
        SELECT * INTO v_prod FROM public.products WHERE id = (v_item ->> 'product_id')::UUID AND business_id = p_business_id FOR UPDATE;
        v_qty := (v_item ->> 'quantity')::NUMERIC;
        v_cost := (v_item ->> 'purchase_price')::NUMERIC;
        v_new_stock := v_prod.stock_quantity + v_qty;

        INSERT INTO public.purchase_items (business_id, purchase_id, product_id, product_name, quantity, purchase_price, line_total)
        VALUES (p_business_id, v_pur_id, v_prod.id, v_prod.name, v_qty, v_cost, v_qty * v_cost);

        UPDATE public.products SET stock_quantity = v_new_stock, purchase_price = v_cost, updated_at = NOW() WHERE id = v_prod.id;
        INSERT INTO public.inventory (business_id, product_id, quantity_on_hand, last_restocked_at)
        VALUES (p_business_id, v_prod.id, v_new_stock, NOW())
        ON CONFLICT (product_id) DO UPDATE SET quantity_on_hand = v_new_stock, last_restocked_at = NOW(), updated_at = NOW();

        INSERT INTO public.stock_movements (business_id, product_id, movement_type, quantity_delta, stock_after, reference_id, note, created_by)
        VALUES (p_business_id, v_prod.id, 'purchase', v_qty, v_new_stock, v_pur_id, 'Purchase ' || v_pur_no, v_uid);
    END LOOP;

    IF p_supplier_id IS NOT NULL THEN
        UPDATE public.suppliers SET current_due = current_due + v_due, updated_at = NOW()
        WHERE id = p_supplier_id AND business_id = p_business_id
        RETURNING current_due INTO v_sup_due;

        INSERT INTO public.supplier_ledgers (business_id, supplier_id, entry_type, reference_id, reference_no, debit_amount, credit_amount, balance_after, note, created_by)
        VALUES (p_business_id, p_supplier_id, 'purchase', v_pur_id, v_pur_no, COALESCE(p_paid_amount, 0), v_grand_total, COALESCE(v_sup_due, 0), 'Purchase ' || v_pur_no, v_uid);
    END IF;

    IF COALESCE(p_paid_amount, 0) > 0 THEN
        INSERT INTO public.payments (business_id, party_type, supplier_id, party_name, direction, amount, payment_method, receipt_number, reference_note, created_by)
        VALUES (p_business_id, 'supplier', p_supplier_id, COALESCE(NULLIF(p_supplier_name, ''), 'General Supplier'), 'out', p_paid_amount, COALESCE(p_payment_method, 'cash'), 'PAY-' || v_pur_no, 'Supplier purchase payment', v_uid);
    END IF;

    INSERT INTO public.notifications (business_id, user_id, type, title, message)
    VALUES (p_business_id, v_owner_id, 'new_purchase', 'New Purchase Recorded', 'Purchase ' || v_pur_no || ' for BDT ' || v_grand_total);

    RETURN jsonb_build_object('purchase_id', v_pur_id, 'purchase_number', v_pur_no, 'grand_total', v_grand_total, 'due_amount', v_due);
END;
$$;

-- F. Record Customer Due Collection / Supplier Payment
CREATE OR REPLACE FUNCTION public.record_payment_atomic(
    p_business_id UUID,
    p_party_type TEXT,
    p_party_id UUID,
    p_amount NUMERIC,
    p_payment_method TEXT,
    p_note TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_rcp TEXT;
    v_name TEXT;
    v_balance NUMERIC;
    v_owner_id UUID;
BEGIN
    IF NOT public.is_business_member(p_business_id) THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    IF NOT public.is_business_active(p_business_id) THEN RAISE EXCEPTION 'Subscription inactive'; END IF;
    IF p_amount <= 0 THEN RAISE EXCEPTION 'Amount must be positive'; END IF;

    SELECT owner_id INTO v_owner_id FROM public.businesses WHERE id = p_business_id;
    v_rcp := 'PMT-' || TO_CHAR(NOW(), 'YYMMDD') || '-' || UPPER(SUBSTRING(REPLACE(gen_random_uuid()::TEXT, '-', ''), 1, 5));

    IF p_party_type = 'customer' THEN
        UPDATE public.customers SET current_due = GREATEST(0, current_due - p_amount), updated_at = NOW()
        WHERE id = p_party_id AND business_id = p_business_id
        RETURNING name, current_due INTO v_name, v_balance;

        INSERT INTO public.payments (business_id, party_type, customer_id, party_name, direction, amount, payment_method, receipt_number, reference_note, created_by)
        VALUES (p_business_id, 'customer', p_party_id, v_name, 'in', p_amount, p_payment_method, v_rcp, p_note, v_uid);

        INSERT INTO public.customer_ledgers (business_id, customer_id, entry_type, reference_no, debit_amount, credit_amount, balance_after, note, created_by)
        VALUES (p_business_id, p_party_id, 'payment', v_rcp, 0, p_amount, v_balance, COALESCE(NULLIF(p_note, ''), 'Due collection'), v_uid);

        INSERT INTO public.notifications (business_id, user_id, type, title, message)
        VALUES (p_business_id, v_owner_id, 'customer_payment', 'Customer Payment Received', v_name || ' paid BDT ' || p_amount);
    ELSE
        UPDATE public.suppliers SET current_due = GREATEST(0, current_due - p_amount), updated_at = NOW()
        WHERE id = p_party_id AND business_id = p_business_id
        RETURNING name, current_due INTO v_name, v_balance;

        INSERT INTO public.payments (business_id, party_type, supplier_id, party_name, direction, amount, payment_method, receipt_number, reference_note, created_by)
        VALUES (p_business_id, 'supplier', p_party_id, v_name, 'out', p_amount, p_payment_method, v_rcp, p_note, v_uid);

        INSERT INTO public.supplier_ledgers (business_id, supplier_id, entry_type, reference_no, debit_amount, credit_amount, balance_after, note, created_by)
        VALUES (p_business_id, p_party_id, 'payment', v_rcp, p_amount, 0, v_balance, COALESCE(NULLIF(p_note, ''), 'Supplier payment'), v_uid);

        INSERT INTO public.notifications (business_id, user_id, type, title, message)
        VALUES (p_business_id, v_owner_id, 'supplier_payment', 'Supplier Payment Sent', 'Paid BDT ' || p_amount || ' to ' || v_name);
    END IF;

    RETURN jsonb_build_object('receipt_number', v_rcp, 'balance_after', v_balance);
END;
$$;

-- G. Stock Adjustment & Returns
CREATE OR REPLACE FUNCTION public.adjust_stock_atomic(
    p_business_id UUID,
    p_product_id UUID,
    p_movement_type TEXT,
    p_quantity_delta NUMERIC,
    p_note TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_new_stock NUMERIC;
    v_prod RECORD;
BEGIN
    IF NOT public.has_permission(p_business_id, 'manage_inventory') THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    SELECT * INTO v_prod FROM public.products WHERE id = p_product_id AND business_id = p_business_id FOR UPDATE;
    v_new_stock := GREATEST(0, v_prod.stock_quantity + p_quantity_delta);

    UPDATE public.products SET stock_quantity = v_new_stock, updated_at = NOW() WHERE id = p_product_id;
    INSERT INTO public.inventory (business_id, product_id, quantity_on_hand)
    VALUES (p_business_id, p_product_id, v_new_stock)
    ON CONFLICT (product_id) DO UPDATE SET quantity_on_hand = v_new_stock, updated_at = NOW();

    INSERT INTO public.stock_movements (business_id, product_id, movement_type, quantity_delta, stock_after, note, created_by)
    VALUES (p_business_id, p_product_id, p_movement_type, p_quantity_delta, v_new_stock, p_note, v_uid);

    RETURN jsonb_build_object('stock_after', v_new_stock);
END;
$$;

CREATE OR REPLACE FUNCTION public.process_sale_return_atomic(
    p_business_id UUID,
    p_sale_id UUID,
    p_product_id UUID,
    p_quantity NUMERIC,
    p_refund_amount NUMERIC,
    p_reason TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_ret_no TEXT;
    v_new_stock NUMERIC;
    v_sale RECORD;
BEGIN
    IF NOT public.is_business_member(p_business_id) THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    SELECT * INTO v_sale FROM public.sales WHERE id = p_sale_id AND business_id = p_business_id;
    v_ret_no := 'SR-' || TO_CHAR(NOW(), 'YYMMDD') || '-' || UPPER(SUBSTRING(REPLACE(gen_random_uuid()::TEXT, '-', ''), 1, 4));

    UPDATE public.products SET stock_quantity = stock_quantity + p_quantity, updated_at = NOW()
    WHERE id = p_product_id AND business_id = p_business_id
    RETURNING stock_quantity INTO v_new_stock;

    INSERT INTO public.stock_movements (business_id, product_id, movement_type, quantity_delta, stock_after, reference_id, note, created_by)
    VALUES (p_business_id, p_product_id, 'sale_return', p_quantity, v_new_stock, p_sale_id, 'Sale Return ' || v_ret_no, v_uid);

    INSERT INTO public.sales_returns (business_id, sale_id, product_id, return_number, quantity, refund_amount, reason, processed_by)
    VALUES (p_business_id, p_sale_id, p_product_id, v_ret_no, p_quantity, p_refund_amount, p_reason, v_uid);

    UPDATE public.sales SET status = 'partial_return' WHERE id = p_sale_id;
    IF v_sale.customer_id IS NOT NULL THEN
        UPDATE public.customers SET current_due = GREATEST(0, current_due - p_refund_amount) WHERE id = v_sale.customer_id;
    END IF;

    RETURN jsonb_build_object('return_number', v_ret_no, 'stock_after', v_new_stock);
END;
$$;

-- H. Subscription Payment Submission & Super Admin Review
CREATE OR REPLACE FUNCTION public.submit_subscription_payment(
    p_business_id UUID,
    p_payment_method TEXT,
    p_sender_number TEXT,
    p_transaction_id TEXT,
    p_request_type TEXT DEFAULT 'new'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_price NUMERIC;
    v_req_id UUID;
BEGIN
    IF NOT public.is_business_member(p_business_id) THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    SELECT subscription_price INTO v_price FROM public.app_settings WHERE id = 1;

    INSERT INTO public.subscription_requests (
        business_id, user_id, request_type, amount, payment_method, sender_number, transaction_id, status
    ) VALUES (
        p_business_id, v_uid, COALESCE(p_request_type, 'new'), v_price, p_payment_method, p_sender_number, TRIM(p_transaction_id), 'pending'
    ) RETURNING id INTO v_req_id;

    INSERT INTO public.payment_requests (subscription_request_id, business_id, user_id, method, sender_phone, trx_id, amount)
    VALUES (v_req_id, p_business_id, v_uid, p_payment_method, p_sender_number, TRIM(p_transaction_id), v_price);

    UPDATE public.businesses SET subscription_status = 'processing', updated_at = NOW() WHERE id = p_business_id;

    RETURN jsonb_build_object('request_id', v_req_id, 'status', 'processing');
END;
$$;

CREATE OR REPLACE FUNCTION public.admin_review_subscription(
    p_request_id UUID,
    p_action TEXT,
    p_reason TEXT DEFAULT ''
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_admin UUID := auth.uid();
    v_req RECORD;
    v_months INT;
    v_start TIMESTAMPTZ := NOW();
    v_expiry TIMESTAMPTZ;
BEGIN
    IF NOT public.is_super_admin() THEN RAISE EXCEPTION 'Super Admin role required'; END IF;

    SELECT * INTO v_req FROM public.subscription_requests WHERE id = p_request_id FOR UPDATE;
    IF v_req IS NULL THEN RAISE EXCEPTION 'Request not found'; END IF;
    IF v_req.status = 'approved' AND p_action = 'approve' THEN
        RAISE EXCEPTION 'Duplicate approval prevented: already approved';
    END IF;

    SELECT subscription_duration_months INTO v_months FROM public.app_settings WHERE id = 1;
    v_expiry := v_start + (COALESCE(v_months, 12) || ' months')::INTERVAL;

    IF p_action = 'approve' THEN
        UPDATE public.subscription_requests SET status = 'approved', reviewed_by = v_admin, reviewed_at = NOW() WHERE id = p_request_id;
        UPDATE public.payment_requests SET status = 'verified' WHERE subscription_request_id = p_request_id;
        UPDATE public.businesses SET subscription_status = 'active', subscription_start_at = v_start, subscription_expires_at = v_expiry, updated_at = NOW() WHERE id = v_req.business_id;

        INSERT INTO public.subscriptions (business_id, user_id, status, plan_price, duration_months, start_date, expiry_date, approved_by, approved_at)
        VALUES (v_req.business_id, v_req.user_id, 'active', v_req.amount, COALESCE(v_months, 12), v_start, v_expiry, v_admin, NOW());

        INSERT INTO public.notifications (business_id, user_id, type, title, message)
        VALUES (v_req.business_id, v_req.user_id, 'subscription_approved', 'Subscription Approved',
            'Your HisabNexa 12-month subscription is now Active!');
    ELSIF p_action = 'processing' THEN
        UPDATE public.subscription_requests SET status = 'processing', reviewed_by = v_admin WHERE id = p_request_id;
        UPDATE public.businesses SET subscription_status = 'processing', updated_at = NOW() WHERE id = v_req.business_id;
    ELSIF p_action = 'reject' THEN
        UPDATE public.subscription_requests SET status = 'rejected', rejection_reason = p_reason, reviewed_by = v_admin, reviewed_at = NOW() WHERE id = p_request_id;
        UPDATE public.payment_requests SET status = 'rejected' WHERE subscription_request_id = p_request_id;
        UPDATE public.businesses SET subscription_status = 'rejected', updated_at = NOW() WHERE id = v_req.business_id;

        INSERT INTO public.notifications (business_id, user_id, type, title, message)
        VALUES (v_req.business_id, v_req.user_id, 'subscription_rejected', 'Subscription Rejected',
            COALESCE(NULLIF(p_reason, ''), 'Payment verification failed. Please resubmit valid Transaction ID.'));
    ELSIF p_action = 'suspend' THEN
        UPDATE public.businesses SET subscription_status = 'suspended', updated_at = NOW() WHERE id = v_req.business_id;
    END IF;

    INSERT INTO public.admin_audit_logs (admin_id, action, target_business_id, target_user_id, details)
    VALUES (v_admin, 'SUBSCRIPTION_' || UPPER(p_action), v_req.business_id, v_req.user_id, jsonb_build_object('request_id', p_request_id, 'reason', p_reason));

    RETURN jsonb_build_object('status', 'ok', 'action', p_action);
END;
$$;

-- I. Dashboard Summary RPC (with Profit protection)
CREATE OR REPLACE FUNCTION public.get_dashboard_summary(p_business_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_can_profit BOOLEAN;
    v_total_sales NUMERIC;
    v_total_received NUMERIC;
    v_total_purchases NUMERIC;
    v_total_expenses NUMERIC;
    v_total_income NUMERIC;
    v_total_profit NUMERIC;
    v_cust_due NUMERIC;
    v_sup_due NUMERIC;
    v_cust_count INT;
    v_sup_count INT;
    v_prod_count INT;
    v_low_stock INT;
BEGIN
    IF NOT public.is_business_member(p_business_id) THEN RAISE EXCEPTION 'Unauthorized'; END IF;
    v_can_profit := public.has_permission(p_business_id, 'view_profit');

    SELECT COALESCE(SUM(grand_total), 0), COALESCE(SUM(paid_amount), 0), COALESCE(SUM(total_profit), 0)
    INTO v_total_sales, v_total_received, v_total_profit
    FROM public.sales WHERE business_id = p_business_id;

    SELECT COALESCE(SUM(grand_total), 0) INTO v_total_purchases FROM public.purchases WHERE business_id = p_business_id;
    SELECT COALESCE(SUM(amount), 0) INTO v_total_expenses FROM public.expenses WHERE business_id = p_business_id;
    SELECT COALESCE(SUM(amount), 0) INTO v_total_income FROM public.income WHERE business_id = p_business_id;
    SELECT COALESCE(SUM(current_due), 0), COUNT(*) INTO v_cust_due, v_cust_count FROM public.customers WHERE business_id = p_business_id;
    SELECT COALESCE(SUM(current_due), 0), COUNT(*) INTO v_sup_due, v_sup_count FROM public.suppliers WHERE business_id = p_business_id;
    SELECT COUNT(*), COUNT(*) FILTER (WHERE stock_quantity <= min_stock) INTO v_prod_count, v_low_stock FROM public.products WHERE business_id = p_business_id;

    RETURN jsonb_build_object(
        'total_sales', v_total_sales,
        'total_received', v_total_received,
        'total_purchases', v_total_purchases,
        'total_expenses', v_total_expenses,
        'total_income', v_total_income,
        'total_profit', CASE WHEN v_can_profit THEN (v_total_profit + v_total_income - v_total_expenses) ELSE NULL END,
        'can_view_profit', v_can_profit,
        'total_customer_due', v_cust_due,
        'total_supplier_due', v_sup_due,
        'total_customers', v_cust_count,
        'total_suppliers', v_sup_count,
        'total_products', v_prod_count,
        'low_stock_products', v_low_stock
    );
END;
$$;

-- J. Add & Remove Salesman Member RPCs
CREATE OR REPLACE FUNCTION public.add_salesman_member(
    p_business_id UUID,
    p_user_id UUID,
    p_full_name TEXT,
    p_phone TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_owner UUID;
    v_norm_phone TEXT;
    v_member_id UUID;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
    SELECT owner_id INTO v_owner FROM public.businesses WHERE id = p_business_id;
    IF v_owner IS NULL THEN RAISE EXCEPTION 'Business not found'; END IF;
    IF v_owner <> v_uid AND NOT public.has_permission(p_business_id, 'manage_staff') THEN
        RAISE EXCEPTION 'Only the business owner can add a salesman';
    END IF;

    v_norm_phone := COALESCE(public.normalize_phone(p_phone), BTRIM(p_phone));

    INSERT INTO public.business_members (
        business_id, user_id, role_id, staff_name, staff_phone, custom_permissions, is_active
    ) VALUES (
        p_business_id,
        p_user_id,
        'sales_staff',
        BTRIM(p_full_name),
        v_norm_phone,
        jsonb_build_object(
            'edit_sale_price', TRUE,
            'view_purchase_price', FALSE,
            'view_profit', FALSE,
            'manage_purchases', FALSE,
            'view_financial_reports', FALSE
        ),
        TRUE
    )
    ON CONFLICT (business_id, user_id) DO UPDATE SET
        role_id = 'sales_staff',
        staff_name = EXCLUDED.staff_name,
        staff_phone = EXCLUDED.staff_phone,
        is_active = TRUE
    RETURNING id INTO v_member_id;

    RETURN jsonb_build_object('member_id', v_member_id, 'role_id', 'sales_staff');
END;
$$;

CREATE OR REPLACE FUNCTION public.remove_business_member(
    p_business_id UUID,
    p_member_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid UUID := auth.uid();
    v_owner UUID;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
    SELECT owner_id INTO v_owner FROM public.businesses WHERE id = p_business_id;
    IF v_owner <> v_uid AND NOT public.has_permission(p_business_id, 'manage_staff') THEN
        RAISE EXCEPTION 'Unauthorized';
    END IF;

    DELETE FROM public.business_members
    WHERE id = p_member_id AND business_id = p_business_id AND role_id <> 'business_owner';

    RETURN jsonb_build_object('status', 'removed');
END;
$$;

-- ----------------------------------------------------------------------------
-- 12. SCHEMA, TABLE, SEQUENCE & FUNCTION GRANTS (FIXES 42501 PERMISSION ERRORS)
-- ----------------------------------------------------------------------------

GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;

-- Anonymous users only need read access to public app_settings/roles/permissions and boolean RPCs
GRANT SELECT ON TABLE public.roles, public.permissions, public.app_settings TO anon;

-- Authenticated users receive table/sequence privileges enforced strictly by RLS policies
GRANT SELECT ON TABLE public.roles, public.permissions TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    public.profiles,
    public.app_settings,
    public.businesses,
    public.business_members,
    public.business_settings,
    public.customers,
    public.suppliers,
    public.customer_ledgers,
    public.supplier_ledgers,
    public.product_categories,
    public.products,
    public.inventory,
    public.stock_movements,
    public.sales,
    public.sale_items,
    public.purchases,
    public.purchase_items,
    public.invoices,
    public.sales_returns,
    public.purchase_returns,
    public.expenses,
    public.income,
    public.payments,
    public.subscriptions,
    public.subscription_requests,
    public.payment_requests,
    public.notifications,
    public.admin_audit_logs
TO authenticated;

GRANT ALL ON ALL TABLES IN SCHEMA public TO service_role;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO authenticated, service_role;

-- Explicit RPC execution grants
GRANT EXECUTE ON FUNCTION public.normalize_phone(TEXT) TO anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.is_super_admin_initialized() TO anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.check_phone_available(TEXT) TO anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.is_super_admin() TO anon, authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.is_business_member(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.is_business_active(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_system_role() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_business_subscription_status(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.has_permission(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.bootstrap_super_admin(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.register_business_with_owner(TEXT, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_products_secure(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_sale_atomic(UUID, UUID, TEXT, TEXT, JSONB, NUMERIC, NUMERIC, NUMERIC, TEXT, TEXT, TIMESTAMPTZ) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_purchase_atomic(UUID, UUID, TEXT, TEXT, JSONB, NUMERIC, NUMERIC, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.record_payment_atomic(UUID, TEXT, UUID, NUMERIC, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.adjust_stock_atomic(UUID, UUID, TEXT, NUMERIC, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.process_sale_return_atomic(UUID, UUID, UUID, NUMERIC, NUMERIC, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.submit_subscription_payment(UUID, TEXT, TEXT, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.admin_review_subscription(UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_dashboard_summary(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.add_salesman_member(UUID, UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.remove_business_member(UUID, UUID) TO authenticated, service_role;

-- Ensure Supabase Auth service role can execute auth.users triggers cleanly
DO $$
BEGIN
    GRANT USAGE ON SCHEMA public TO supabase_auth_admin;
    GRANT ALL ON TABLE public.profiles, public.admin_audit_logs TO supabase_auth_admin;
    GRANT EXECUTE ON FUNCTION public.normalize_phone(TEXT) TO supabase_auth_admin;
    GRANT EXECUTE ON FUNCTION public.handle_phone_auth_no_otp() TO supabase_auth_admin;
    GRANT EXECUTE ON FUNCTION public.handle_new_auth_user_profile() TO supabase_auth_admin;
EXCEPTION WHEN undefined_object THEN
    NULL;
END $$;

-- ----------------------------------------------------------------------------
-- 13. STORAGE BUCKETS & POLICIES (NON-BLOCKING IF STORAGE OWNER DIFFERS)
-- ----------------------------------------------------------------------------

DO $$
BEGIN
    INSERT INTO storage.buckets (id, name, public)
    VALUES ('product-images', 'product-images', TRUE),
           ('business-assets', 'business-assets', TRUE)
    ON CONFLICT (id) DO NOTHING;

    DROP POLICY IF EXISTS storage_public_read ON storage.objects;
    CREATE POLICY storage_public_read ON storage.objects FOR SELECT
        USING (bucket_id IN ('product-images', 'business-assets'));

    DROP POLICY IF EXISTS storage_auth_upload ON storage.objects;
    CREATE POLICY storage_auth_upload ON storage.objects FOR INSERT
        WITH CHECK (auth.role() = 'authenticated' AND bucket_id IN ('product-images', 'business-assets'));
EXCEPTION WHEN insufficient_privilege THEN
    RAISE NOTICE 'Storage bucket/policy step skipped due to storage.objects ownership; configure Storage policies in Supabase Dashboard if needed.';
END $$;
