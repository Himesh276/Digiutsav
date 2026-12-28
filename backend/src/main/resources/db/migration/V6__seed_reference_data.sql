-- V6: Reference Data (Config, Feature Flags, Ledger Accounts, 22 Dynamic Categories, Subscription Plans)

INSERT INTO platform_config (config_key, config_value, value_type, description, is_public) VALUES
  ('brand_name', 'UtsavSetu', 'STRING', 'Configurable marketplace brand name', TRUE),
  ('currency_code', 'INR', 'STRING', 'Primary marketplace currency', TRUE),
  ('convenience_fee_bps', '500', 'INTEGER', 'Customer convenience fee in basis points (500 = 5.00%), inclusive of GST', TRUE),
  ('convenience_fee_gst_bps', '1800', 'INTEGER', 'Applicable GST rate inside inclusive convenience fee (1800 = 18.00%)', TRUE),
  ('convenience_fee_inclusive_tax', 'true', 'BOOLEAN', 'Whether convenience fee includes GST', TRUE),
  ('vendor_commission_bps', '0', 'INTEGER', 'Vendor commission in basis points (0 = free onboarding & zero default commission)', TRUE),
  ('payment_gateway_fee_bps', '200', 'INTEGER', 'Estimated payment gateway expense in bps for margin tracking', FALSE),
  ('booking_hold_minutes', '15', 'INTEGER', 'Temporary reservation hold expiry duration in minutes', TRUE),
  ('ad_daily_boost_paise', '9900', 'INTEGER', 'Daily sponsored boost package price (INR 99)', TRUE),
  ('ad_weekly_boost_paise', '49900', 'INTEGER', 'Weekly sponsored boost package price (INR 499)', TRUE),
  ('ad_monthly_boost_paise', '149900', 'INTEGER', 'Monthly sponsored boost package price (INR 1,499)', TRUE)
ON CONFLICT (config_key) DO NOTHING;

INSERT INTO feature_flags (flag_key, enabled, description, rollout_pct) VALUES
  ('reverse_marketplace', TRUE, 'Allow customers to post event briefs for competitive vendor quotes', 100),
  ('planner_portal', TRUE, 'Enable professional event planner portal workspace', 100),
  ('sponsored_listings', TRUE, 'Mix clearly labelled sponsored placements into matching search results', 100),
  ('regional_telugu_labels', TRUE, 'Expose Telugu category labels alongside English', 100),
  ('b2b_vendor_marketplace', FALSE, 'Vendor-to-vendor equipment rental marketplace (Phase 6)', 0),
  ('ai_event_assistant', FALSE, 'Optional AI planning assistant backed by live DB data (Phase 6)', 0)
ON CONFLICT (flag_key) DO NOTHING;

INSERT INTO ledger_accounts (code, name, account_type, description) VALUES
  ('CASH_CLEARING', 'Payment Gateway Clearing Account', 'ASSET', 'Funds collected via marketplace payment aggregator pending settlement'),
  ('VENDOR_PAYABLE', 'Vendor Payable Balances', 'LIABILITY', 'Amounts owed to vendors from captured bookings (0% default commission)'),
  ('PLATFORM_FEE_REVENUE', 'Convenience Fee Revenue (Ex-GST)', 'REVENUE', 'Net platform convenience fee revenue excluding output GST'),
  ('GST_OUTPUT_LIABILITY', 'Output GST Liability', 'LIABILITY', 'GST component collected on convenience fees, subscriptions & ads'),
  ('SUBSCRIPTION_REVENUE', 'SaaS Subscription Revenue', 'REVENUE', 'Recurring vendor subscription revenue excluding tax'),
  ('AD_REVENUE', 'Sponsored Advertising Revenue', 'REVENUE', 'Vendor boost and advertising campaign revenue excluding tax'),
  ('GATEWAY_FEE_EXPENSE', 'Payment Gateway & Settlement Expense', 'EXPENSE', 'Aggregator charges absorbed by the platform'),
  ('REFUND_LIABILITY', 'Customer Refund Payable', 'LIABILITY', 'Approved refunds awaiting gateway settlement')
ON CONFLICT (code) DO NOTHING;

INSERT INTO subscription_plans (code, name, description, monthly_price_paise, annual_price_paise, max_resources, max_branches, entitlements, sort_order) VALUES
  ('FREE', 'Free', 'Essential listing, real-time availability calendar & online/offline booking management at zero cost.', 0, 0, 5, 1,
   '["PUBLIC_LISTING","BASIC_AVAILABILITY_CALENDAR","ONLINE_OFFLINE_BOOKINGS","DIRECT_ENQUIRIES"]'::jsonb, 1),
  ('PROFESSIONAL', 'Professional', 'Growing vendors with multiple resources, digital quotations, CRM & expense tracking.', 49900, 499000, 20, 2,
   '["PUBLIC_LISTING","BASIC_AVAILABILITY_CALENDAR","ONLINE_OFFLINE_BOOKINGS","DIGITAL_QUOTATIONS","VENDOR_CRM","EXPENSE_TRACKING","STAFF_SCHEDULING"]'::jsonb, 2),
  ('BUSINESS', 'Business', 'Multi-branch venues & teams with profitability analytics, invoicing & priority support.', 99900, 999000, 75, 5,
   '["PUBLIC_LISTING","BASIC_AVAILABILITY_CALENDAR","ONLINE_OFFLINE_BOOKINGS","DIGITAL_QUOTATIONS","VENDOR_CRM","EXPENSE_TRACKING","STAFF_SCHEDULING","ADVANCED_ANALYTICS","CUSTOM_INVOICING","API_EXPORT"]'::jsonb, 3),
  ('ENTERPRISE', 'Enterprise', 'Large convention centres & chains with unlimited resources, dedicated onboarding & multi-team controls.', 249900, 2499000, 500, 25,
   '["PUBLIC_LISTING","BASIC_AVAILABILITY_CALENDAR","ONLINE_OFFLINE_BOOKINGS","DIGITAL_QUOTATIONS","VENDOR_CRM","EXPENSE_TRACKING","STAFF_SCHEDULING","ADVANCED_ANALYTICS","CUSTOM_INVOICING","API_EXPORT","MULTI_BRANCH_ADMIN","PRIORITY_SUPPORT"]'::jsonb, 4)
ON CONFLICT (code) DO NOTHING;

INSERT INTO subscription_coupons (code, discount_pct, max_redemptions, valid_until) VALUES
  ('LAUNCH20', 20, 500, NOW() + INTERVAL '365 days')
ON CONFLICT (code) DO NOTHING;

-- 22 Dynamic Vendor Categories
INSERT INTO categories (slug, name, name_te, description, icon_name, default_resource_type, pricing_model, supports_multi_day, supports_partial_qty, default_buffer_mins, sort_order) VALUES
  ('function-halls', 'Function Halls & Convention Centres', 'ఫంక్షన్ హాల్స్ & కన్వెన్షన్ సెంటర్లు', 'Independent halls, mandapams & convention centres with slot & full-day availability.', 'Building2', 'EXCLUSIVE_VENUE', 'PER_SLOT', TRUE, FALSE, 120, 1),
  ('banquet-halls', 'Banquet Halls', 'బాంక్వెట్ హాల్స్', 'Air-conditioned banquet venues for receptions, engagements & corporate dinners.', 'Sparkles', 'EXCLUSIVE_VENUE', 'PER_SLOT', TRUE, FALSE, 90, 2),
  ('hotels-resorts', 'Hotels & Resorts', 'హోటల్స్ & రిసార్ట్స్', 'Destination venues offering event lawns, ballrooms & stay packages.', 'Hotel', 'EXCLUSIVE_VENUE', 'PER_DAY', TRUE, FALSE, 120, 3),
  ('guest-rooms', 'Guest Rooms & Accommodation', 'గెస్ట్ రూమ్స్ & వసతి', 'Room blocks and suites for wedding guests with night-by-night inventory.', 'BedDouble', 'ROOM_INVENTORY', 'PER_NIGHT', TRUE, TRUE, 120, 4),
  ('catering', 'Catering Services', 'క్యాటరింగ్ సేవలు', 'Traditional, multi-cuisine & live counter catering with guest capacity tracking.', 'UtensilsCrossed', 'CAPACITY_SERVICE', 'PER_PLATE', TRUE, TRUE, 180, 5),
  ('photography', 'Photography & Videography', 'ఫోటోగ్రఫీ & వీడియోగ్రఫీ', 'Candid, cinematic & traditional teams with independent crew scheduling.', 'Camera', 'TEAM_CREW', 'PER_DAY', TRUE, FALSE, 60, 6),
  ('tent-houses', 'Tent Houses', 'టెంట్ హౌసులు', 'Shamiyanas, mandaps, chairs, tables & staging inventory rentals.', 'Tent', 'RENTAL_INVENTORY', 'PER_UNIT_DAY', TRUE, TRUE, 180, 7),
  ('equipment-rentals', 'Equipment Rentals', 'పరికరాల అద్దె', 'AV screens, LED walls, furniture & event production gear.', 'Package', 'RENTAL_INVENTORY', 'PER_UNIT_DAY', TRUE, TRUE, 120, 8),
  ('decorations', 'Event Decorations', 'ఈవెంట్ డెకరేషన్స్', 'Stage styling, floral arches, theme setups & venue transformations.', 'Flower2', 'TEAM_CREW', 'PER_EVENT', TRUE, FALSE, 180, 9),
  ('florists', 'Florists', 'ఫ్లోరిస్టులు', 'Fresh floral garlands, mandap flowers & table arrangements.', 'Flower', 'CAPACITY_SERVICE', 'PER_EVENT', TRUE, TRUE, 90, 10),
  ('makeup-artists', 'Makeup Artists', 'మేకప్ ఆర్టిస్టులు', 'Bridal, groom & family makeup artists with slot booking.', 'Brush', 'TEAM_CREW', 'PER_SLOT', FALSE, FALSE, 60, 11),
  ('mehendi-artists', 'Mehendi Artists', 'మెహందీ ఆర్టిస్టులు', 'Traditional bridal and guest mehendi artistry teams.', 'Palette', 'TEAM_CREW', 'PER_SLOT', FALSE, FALSE, 30, 12),
  ('priests', 'Priests & Purohits', 'పురోహితులు', 'Vedic priests for weddings, griha pravesh & religious ceremonies.', 'Flame', 'TEAM_CREW', 'PER_SLOT', FALSE, FALSE, 60, 13),
  ('entertainment', 'Entertainment Services', 'వినోద సేవలు', 'Live bands, classical dancers, anchors & cultural performers.', 'Music', 'TEAM_CREW', 'PER_SLOT', TRUE, FALSE, 60, 14),
  ('dj-sound', 'DJs & Sound Systems', 'డీజే & సౌండ్ సిస్టమ్స్', 'Line-array sound rigs, DJ consoles & acoustic setups.', 'Volume2', 'RENTAL_INVENTORY', 'PER_EVENT', TRUE, TRUE, 120, 15),
  ('lighting', 'Lighting Services', 'లైటింగ్ సేవలు', 'Architectural uplighting, fairy lights, stage trusses & intelligent beams.', 'Lightbulb', 'RENTAL_INVENTORY', 'PER_EVENT', TRUE, TRUE, 120, 16),
  ('transportation', 'Transportation', 'రవాణా సేవలు', 'Guest shuttles, luxury buses & coordinated airport transfers.', 'Bus', 'VEHICLE', 'PER_DAY', TRUE, FALSE, 60, 17),
  ('vehicle-rentals', 'Vehicle Rentals', 'వాహనాల అద్దె', 'Bridal luxury cars, vintage rides & SUV fleets.', 'Car', 'VEHICLE', 'PER_DAY', TRUE, FALSE, 60, 18),
  ('wedding-planners', 'Wedding Planners', 'వెడ్డింగ్ ప్లానర్లు', 'End-to-end wedding design, budgeting & on-day coordination.', 'CalendarHeart', 'PACKAGE_SERVICE', 'PER_EVENT', TRUE, FALSE, 60, 19),
  ('corporate-planners', 'Corporate Event Planners', 'కార్పొరేట్ ఈవెంట్ ప్లానర్లు', 'Conferences, offsites, product launches & college fests.', 'Briefcase', 'PACKAGE_SERVICE', 'PER_EVENT', TRUE, FALSE, 60, 20),
  ('invitations', 'Invitation Services', 'ఆహ్వాన పత్రికలు', 'Print & digital wedding cards, video invites & gifting boxes.', 'MailOpen', 'CAPACITY_SERVICE', 'PER_EVENT', FALSE, TRUE, 0, 21),
  ('generators', 'Generator & Power Backup', 'జనరేటర్లు & పవర్ బ్యాకప్', 'Silent DG sets and power distribution for outdoor events.', 'Zap', 'RENTAL_INVENTORY', 'PER_DAY', TRUE, TRUE, 120, 22)
ON CONFLICT (slug) DO NOTHING;

-- Sample dynamic category attributes (extensible by admins via API without code changes)
INSERT INTO category_attributes (category_id, attribute_key, label, data_type, options, filterable, required, sort_order)
SELECT c.id, a.k, a.lbl, a.dt, a.opts::jsonb, a.flt, a.req, a.ord
FROM categories c
JOIN (VALUES
  ('function-halls', 'ac_available', 'Air Conditioned', 'BOOLEAN', '[]', TRUE, TRUE, 1),
  ('function-halls', 'parking_capacity', 'Parking Spaces', 'NUMBER', '[]', TRUE, FALSE, 2),
  ('function-halls', 'food_policy', 'Catering Policy', 'SINGLE_SELECT', '["In-house only","Outside allowed","Both options"]', TRUE, FALSE, 3),
  ('catering', 'cuisine_types', 'Cuisines Offered', 'MULTI_SELECT', '["South Indian","North Indian","Telugu Traditional","Chinese","Continental","Live Counters"]', TRUE, TRUE, 1),
  ('catering', 'veg_only', 'Pure Vegetarian Option', 'BOOLEAN', '[]', TRUE, FALSE, 2),
  ('photography', 'drone_included', 'Drone Coverage Available', 'BOOLEAN', '[]', TRUE, FALSE, 1),
  ('photography', 'deliverables', 'Deliverables', 'MULTI_SELECT', '["Candid Photos","Traditional Video","Cinematic Film","Photo Album","Raw Footage"]', FALSE, FALSE, 2),
  ('guest-rooms', 'room_type', 'Room Type', 'SINGLE_SELECT', '["Standard","Deluxe","Suite","Dormitory"]', TRUE, TRUE, 1)
) AS a(slug, k, lbl, dt, opts, flt, req, ord) ON c.slug = a.slug
ON CONFLICT (category_id, attribute_key) DO NOTHING;
