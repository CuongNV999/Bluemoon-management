--
-- PostgreSQL database dump
--

\restrict ijuHi7XEgxuNpeXSIdFT9ll08nONiBOEFzcLinEhVBzN48ZZ69a2EMN6lTJw3UG

-- Dumped from database version 16.16
-- Dumped by pg_dump version 16.16

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: apartments; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.apartments (
    apartment_id integer NOT NULL,
    room_number character varying(20) NOT NULL,
    floor integer NOT NULL,
    area_m2 numeric(10,2) NOT NULL,
    motorbike_count integer DEFAULT 0 NOT NULL,
    car_count integer DEFAULT 0 NOT NULL,
    status character varying(50) DEFAULT 'OCCUPIED'::character varying NOT NULL,
    CONSTRAINT chk_apartments_area CHECK ((area_m2 > (0)::numeric)),
    CONSTRAINT chk_apartments_car CHECK ((car_count >= 0)),
    CONSTRAINT chk_apartments_floor CHECK ((floor > 0)),
    CONSTRAINT chk_apartments_motorbike CHECK ((motorbike_count >= 0)),
    CONSTRAINT chk_apartments_status CHECK (((status)::text = ANY ((ARRAY['OCCUPIED'::character varying, 'VACANT'::character varying, 'MAINTENANCE'::character varying])::text[])))
);


ALTER TABLE public.apartments OWNER TO postgres;

--
-- Name: apartments_apartment_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.apartments_apartment_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.apartments_apartment_id_seq OWNER TO postgres;

--
-- Name: apartments_apartment_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.apartments_apartment_id_seq OWNED BY public.apartments.apartment_id;


--
-- Name: bill_details; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.bill_details (
    detail_id integer NOT NULL,
    bill_id integer NOT NULL,
    fee_type_id integer NOT NULL,
    quantity numeric(15,2) DEFAULT 1.00 NOT NULL,
    unit_price numeric(15,2) DEFAULT 0.00 NOT NULL,
    subtotal numeric(15,2) DEFAULT 0.00 NOT NULL,
    CONSTRAINT chk_details_price CHECK ((unit_price >= (0)::numeric)),
    CONSTRAINT chk_details_quantity CHECK ((quantity >= (0)::numeric)),
    CONSTRAINT chk_details_subtotal CHECK ((subtotal >= (0)::numeric))
);


ALTER TABLE public.bill_details OWNER TO postgres;

--
-- Name: bill_details_detail_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.bill_details_detail_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.bill_details_detail_id_seq OWNER TO postgres;

--
-- Name: bill_details_detail_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.bill_details_detail_id_seq OWNED BY public.bill_details.detail_id;


--
-- Name: bills; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.bills (
    bill_id integer NOT NULL,
    apartment_id integer NOT NULL,
    fee_period_id integer NOT NULL,
    total_amount numeric(15,2) DEFAULT 0.00 NOT NULL,
    paid_amount numeric(15,2) DEFAULT 0.00 NOT NULL,
    debt_amount numeric(15,2) DEFAULT 0.00 NOT NULL,
    payment_status character varying(50) DEFAULT 'Chưa nộp'::character varying NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_bills_payment_status CHECK (((payment_status)::text = ANY ((ARRAY['Đã nộp'::character varying, 'Chưa nộp'::character varying, 'Còn nợ'::character varying])::text[])))
);


ALTER TABLE public.bills OWNER TO postgres;

--
-- Name: bills_bill_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.bills_bill_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.bills_bill_id_seq OWNER TO postgres;

--
-- Name: bills_bill_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.bills_bill_id_seq OWNED BY public.bills.bill_id;


--
-- Name: demographic_changes; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.demographic_changes (
    change_id integer NOT NULL,
    resident_id integer NOT NULL,
    household_id integer NOT NULL,
    change_type character varying(50) NOT NULL,
    start_date date NOT NULL,
    end_date date,
    reason text,
    destination_address character varying(255),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_changes_type CHECK (((change_type)::text = ANY ((ARRAY['Tạm trú'::character varying, 'Tạm vắng'::character varying, 'Chuyển đi'::character varying, 'Tách hộ'::character varying, 'Khai tử'::character varying])::text[])))
);


ALTER TABLE public.demographic_changes OWNER TO postgres;

--
-- Name: demographic_changes_change_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.demographic_changes_change_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.demographic_changes_change_id_seq OWNER TO postgres;

--
-- Name: demographic_changes_change_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.demographic_changes_change_id_seq OWNED BY public.demographic_changes.change_id;


--
-- Name: fee_periods; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.fee_periods (
    fee_period_id integer NOT NULL,
    month integer NOT NULL,
    year integer NOT NULL,
    period_name character varying(100) NOT NULL,
    due_date date NOT NULL,
    status character varying(50) DEFAULT 'OPEN'::character varying NOT NULL,
    CONSTRAINT chk_fee_period_month CHECK (((month >= 1) AND (month <= 12))),
    CONSTRAINT chk_fee_period_status CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'CLOSED'::character varying, 'PROCESSING'::character varying])::text[]))),
    CONSTRAINT chk_fee_period_year CHECK ((year >= 2000))
);


ALTER TABLE public.fee_periods OWNER TO postgres;

--
-- Name: fee_periods_fee_period_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.fee_periods_fee_period_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fee_periods_fee_period_id_seq OWNER TO postgres;

--
-- Name: fee_periods_fee_period_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.fee_periods_fee_period_id_seq OWNED BY public.fee_periods.fee_period_id;


--
-- Name: fee_types; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.fee_types (
    fee_type_id integer NOT NULL,
    fee_code character varying(50) NOT NULL,
    fee_name character varying(100) NOT NULL,
    fee_category character varying(50) NOT NULL,
    calculation_unit character varying(50) NOT NULL,
    default_unit_price numeric(15,2) DEFAULT 0.00 NOT NULL,
    is_mandatory boolean DEFAULT true NOT NULL,
    CONSTRAINT chk_fee_types_category CHECK (((fee_category)::text = ANY ((ARRAY['Bắt buộc'::character varying, 'Tự nguyện'::character varying])::text[]))),
    CONSTRAINT chk_fee_types_price CHECK ((default_unit_price >= (0)::numeric))
);


ALTER TABLE public.fee_types OWNER TO postgres;

--
-- Name: fee_types_fee_type_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.fee_types_fee_type_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fee_types_fee_type_id_seq OWNER TO postgres;

--
-- Name: fee_types_fee_type_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.fee_types_fee_type_id_seq OWNED BY public.fee_types.fee_type_id;


--
-- Name: households; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.households (
    household_id integer NOT NULL,
    household_code character varying(50) NOT NULL,
    apartment_id integer NOT NULL,
    owner_resident_id integer,
    date_issued date DEFAULT CURRENT_DATE NOT NULL,
    status character varying(50) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT chk_households_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'MOVED'::character varying, 'TRANSFERRED'::character varying])::text[])))
);


ALTER TABLE public.households OWNER TO postgres;

--
-- Name: households_household_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.households_household_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.households_household_id_seq OWNER TO postgres;

--
-- Name: households_household_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.households_household_id_seq OWNED BY public.households.household_id;


--
-- Name: payment_receipts; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.payment_receipts (
    receipt_id integer NOT NULL,
    receipt_code character varying(50) NOT NULL,
    bill_id integer NOT NULL,
    collector_user_id integer NOT NULL,
    amount_paid numeric(15,2) NOT NULL,
    payment_method character varying(50) NOT NULL,
    payment_date date DEFAULT CURRENT_DATE NOT NULL,
    notes text,
    CONSTRAINT chk_receipts_amount CHECK ((amount_paid > (0)::numeric)),
    CONSTRAINT chk_receipts_method CHECK (((payment_method)::text = ANY ((ARRAY['Tiền mặt'::character varying, 'Chuyển khoản'::character varying, 'Thẻ ngân hàng'::character varying, 'Ví điện tử'::character varying])::text[])))
);


ALTER TABLE public.payment_receipts OWNER TO postgres;

--
-- Name: payment_receipts_receipt_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.payment_receipts_receipt_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.payment_receipts_receipt_id_seq OWNER TO postgres;

--
-- Name: payment_receipts_receipt_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.payment_receipts_receipt_id_seq OWNED BY public.payment_receipts.receipt_id;


--
-- Name: residents; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.residents (
    resident_id integer NOT NULL,
    household_id integer,
    full_name character varying(100) NOT NULL,
    dob date NOT NULL,
    gender character varying(10) NOT NULL,
    id_card character varying(20),
    relation_with_owner character varying(50) NOT NULL,
    phone character varying(20),
    hometown character varying(255),
    occupation character varying(100),
    status character varying(50) DEFAULT 'Thường trú'::character varying NOT NULL,
    CONSTRAINT chk_residents_gender CHECK (((gender)::text = ANY ((ARRAY['Nam'::character varying, 'Nữ'::character varying, 'Khác'::character varying])::text[]))),
    CONSTRAINT chk_residents_status CHECK (((status)::text = ANY ((ARRAY['Thường trú'::character varying, 'Tạm trú'::character varying, 'Tạm vắng'::character varying, 'Đã chuyển đi'::character varying, 'Đã qua đời'::character varying])::text[])))
);


ALTER TABLE public.residents OWNER TO postgres;

--
-- Name: residents_resident_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.residents_resident_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.residents_resident_id_seq OWNER TO postgres;

--
-- Name: residents_resident_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.residents_resident_id_seq OWNED BY public.residents.resident_id;


--
-- Name: users; Type: TABLE; Schema: public; Owner: postgres
--

CREATE TABLE public.users (
    user_id integer NOT NULL,
    username character varying(50) NOT NULL,
    password_hash character varying(255) NOT NULL,
    full_name character varying(100) NOT NULL,
    role character varying(50) NOT NULL,
    status character varying(50) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT chk_users_role CHECK (((role)::text = ANY ((ARRAY['ADMIN'::character varying, 'ACCOUNTANT'::character varying, 'MANAGER'::character varying])::text[]))),
    CONSTRAINT chk_users_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'LOCKED'::character varying])::text[])))
);


ALTER TABLE public.users OWNER TO postgres;

--
-- Name: users_user_id_seq; Type: SEQUENCE; Schema: public; Owner: postgres
--

CREATE SEQUENCE public.users_user_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.users_user_id_seq OWNER TO postgres;

--
-- Name: users_user_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: postgres
--

ALTER SEQUENCE public.users_user_id_seq OWNED BY public.users.user_id;


--
-- Name: apartments apartment_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.apartments ALTER COLUMN apartment_id SET DEFAULT nextval('public.apartments_apartment_id_seq'::regclass);


--
-- Name: bill_details detail_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bill_details ALTER COLUMN detail_id SET DEFAULT nextval('public.bill_details_detail_id_seq'::regclass);


--
-- Name: bills bill_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bills ALTER COLUMN bill_id SET DEFAULT nextval('public.bills_bill_id_seq'::regclass);


--
-- Name: demographic_changes change_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.demographic_changes ALTER COLUMN change_id SET DEFAULT nextval('public.demographic_changes_change_id_seq'::regclass);


--
-- Name: fee_periods fee_period_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_periods ALTER COLUMN fee_period_id SET DEFAULT nextval('public.fee_periods_fee_period_id_seq'::regclass);


--
-- Name: fee_types fee_type_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_types ALTER COLUMN fee_type_id SET DEFAULT nextval('public.fee_types_fee_type_id_seq'::regclass);


--
-- Name: households household_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.households ALTER COLUMN household_id SET DEFAULT nextval('public.households_household_id_seq'::regclass);


--
-- Name: payment_receipts receipt_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_receipts ALTER COLUMN receipt_id SET DEFAULT nextval('public.payment_receipts_receipt_id_seq'::regclass);


--
-- Name: residents resident_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.residents ALTER COLUMN resident_id SET DEFAULT nextval('public.residents_resident_id_seq'::regclass);


--
-- Name: users user_id; Type: DEFAULT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.users ALTER COLUMN user_id SET DEFAULT nextval('public.users_user_id_seq'::regclass);


--
-- Data for Name: apartments; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.apartments (apartment_id, room_number, floor, area_m2, motorbike_count, car_count, status) FROM stdin;
1	P101	1	70.50	2	0	OCCUPIED
2	P102	1	85.00	3	1	OCCUPIED
3	P103	1	65.00	1	0	OCCUPIED
4	P104	1	110.00	2	1	OCCUPIED
5	P201	2	70.50	2	0	OCCUPIED
6	P202	2	85.00	2	1	OCCUPIED
7	P203	2	65.00	1	0	OCCUPIED
8	P204	2	110.00	3	1	OCCUPIED
9	P301	3	75.00	2	0	OCCUPIED
10	P302	3	90.00	2	1	OCCUPIED
11	P303	3	68.50	1	0	OCCUPIED
12	P304	3	120.00	4	2	OCCUPIED
13	P401	4	75.00	2	0	OCCUPIED
14	P402	4	90.00	3	1	OCCUPIED
15	P403	4	68.50	1	0	OCCUPIED
16	P404	4	120.00	2	1	OCCUPIED
17	P501	5	80.00	2	0	OCCUPIED
18	P502	5	95.50	2	1	OCCUPIED
19	P503	5	72.00	2	0	OCCUPIED
20	P504	5	125.00	3	2	OCCUPIED
21	P601	6	80.00	0	0	VACANT
22	P602	6	95.50	0	0	VACANT
23	P603	6	72.00	0	0	MAINTENANCE
24	P604	6	130.00	2	1	OCCUPIED
\.


--
-- Data for Name: bill_details; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.bill_details (detail_id, bill_id, fee_type_id, quantity, unit_price, subtotal) FROM stdin;
1	4	1	70.50	12000.00	846000.00
2	4	2	70.50	5000.00	352500.00
3	4	3	2.00	100000.00	200000.00
4	4	5	10.00	15000.00	150000.00
5	4	6	1.00	30000.00	30000.00
6	4	7	1.00	50000.00	50000.00
7	4	8	1.00	70000.00	70000.00
8	4	11	1.00	100000.00	100000.00
9	5	1	85.00	12000.00	1020000.00
10	5	2	85.00	5000.00	425000.00
11	5	3	3.00	100000.00	300000.00
12	5	4	1.00	1200000.00	1200000.00
13	5	5	15.00	15000.00	225000.00
14	5	6	1.00	30000.00	30000.00
15	5	7	1.00	50000.00	50000.00
16	5	8	1.00	70000.00	70000.00
17	5	10	1.00	50000.00	50000.00
18	5	11	1.00	25000.00	25000.00
19	6	1	65.00	12000.00	780000.00
20	6	2	65.00	5000.00	325000.00
21	6	3	1.00	100000.00	100000.00
22	6	5	10.00	15000.00	150000.00
23	6	6	1.00	30000.00	30000.00
24	6	7	1.00	50000.00	50000.00
25	6	8	1.00	70000.00	70000.00
26	6	9	1.00	50000.00	50000.00
27	7	1	110.00	12000.00	1320000.00
28	7	2	110.00	5000.00	550000.00
29	7	3	2.00	100000.00	200000.00
30	7	4	1.00	1200000.00	1200000.00
31	7	5	15.00	15000.00	225000.00
32	7	6	1.00	30000.00	30000.00
33	7	7	1.00	50000.00	50000.00
34	7	8	1.00	70000.00	70000.00
35	7	11	1.00	125000.00	125000.00
36	9	1	85.00	12000.00	1020000.00
37	9	2	85.00	5000.00	425000.00
38	9	3	2.00	100000.00	200000.00
39	9	4	1.00	1200000.00	1200000.00
40	9	5	20.00	15000.00	300000.00
41	9	6	1.00	30000.00	30000.00
42	9	7	1.00	50000.00	50000.00
43	9	8	1.00	70000.00	70000.00
\.


--
-- Data for Name: bills; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.bills (bill_id, apartment_id, fee_period_id, total_amount, paid_amount, debt_amount, payment_status, created_at) FROM stdin;
1	1	1	1696000.00	1696000.00	0.00	Đã nộp	2026-09-01 08:00:00
2	2	1	3290000.00	3290000.00	0.00	Đã nộp	2026-09-01 08:00:00
3	3	1	1455000.00	1455000.00	0.00	Đã nộp	2026-09-01 08:00:00
4	1	2	1698500.00	1698500.00	0.00	Đã nộp	2026-10-01 08:00:00
5	2	2	3395000.00	3395000.00	0.00	Đã nộp	2026-10-01 08:00:00
6	3	2	1555000.00	0.00	1555000.00	Chưa nộp	2026-10-01 08:00:00
7	4	2	3770000.00	2000000.00	1770000.00	Còn nợ	2026-10-01 08:00:00
8	5	2	1698500.00	0.00	1698500.00	Chưa nộp	2026-10-01 08:00:00
9	6	2	3295000.00	3295000.00	0.00	Đã nộp	2026-10-01 08:00:00
10	8	2	3870000.00	0.00	3870000.00	Chưa nộp	2026-10-01 08:00:00
11	9	2	1775000.00	1775000.00	0.00	Đã nộp	2026-10-01 08:00:00
12	12	2	5440000.00	3000000.00	2440000.00	Còn nợ	2026-10-01 08:00:00
13	14	2	3480000.00	0.00	3480000.00	Chưa nộp	2026-10-01 08:00:00
\.


--
-- Data for Name: demographic_changes; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.demographic_changes (change_id, resident_id, household_id, change_type, start_date, end_date, reason, destination_address, created_at) FROM stdin;
1	55	21	Tạm trú	2024-09-01	2025-08-31	Đăng ký tạm trú đi học đại học tại Hà Nội	\N	2026-12-21 00:23:01.326359
2	6	2	Tạm vắng	2026-06-01	2026-12-31	Đi trao đổi sinh viên quốc tế tại Nhật Bản	Tokyo, Japan	2026-12-21 00:23:01.326359
3	12	4	Tạm vắng	2026-08-15	2026-11-15	Đi công tác dự án tại Đà Nẵng	Quận Hải Châu, TP Đà Nẵng	2026-12-21 00:23:01.326359
\.


--
-- Data for Name: fee_periods; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.fee_periods (fee_period_id, month, year, period_name, due_date, status) FROM stdin;
1	9	2026	Kỳ thu phí Tháng 09/2026	2026-09-25	CLOSED
2	10	2026	Kỳ thu phí Tháng 10/2026	2026-10-25	OPEN
3	11	2026	Kỳ thu phí Tháng 11/2026	2026-11-25	PROCESSING
\.


--
-- Data for Name: fee_types; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.fee_types (fee_type_id, fee_code, fee_name, fee_category, calculation_unit, default_unit_price, is_mandatory) FROM stdin;
1	FEE_MGMT	Phí dịch vụ quản lý chung cư	Bắt buộc	m2/tháng	12000.00	t
2	FEE_MAINT	Phí bảo trì tòa nhà và thang máy	Bắt buộc	m2/tháng	5000.00	t
3	FEE_MOTORBIKE	Phí trông giữ xe máy	Bắt buộc	xe/tháng	100000.00	t
4	FEE_CAR	Phí trông giữ xe ô tô	Bắt buộc	xe/tháng	1200000.00	t
5	FEE_WATER	Tiền nước sinh hoạt	Bắt buộc	m3	15000.00	t
6	FEE_GARBAGE	Phí vệ sinh gom rác	Bắt buộc	hộ/tháng	30000.00	t
7	FEE_SECURITY	Phí an ninh và trật tự chung cư	Bắt buộc	hộ/tháng	50000.00	t
8	FEE_LIGHTING	Điện chiếu sáng công cộng	Bắt buộc	hộ/tháng	70000.00	t
9	FUND_POOR	Quỹ vì người nghèo	Tự nguyện	hộ/tháng	50000.00	f
10	FUND_STUDY	Quỹ khuyến học thiếu niên	Tự nguyện	hộ/tháng	50000.00	f
11	FUND_MID_AUTUMN	Quỹ Tết Trung thu thiếu nhi	Tự nguyện	hộ/tháng	100000.00	f
12	FUND_FLOOD	Quỹ ủng hộ đồng bào bão lụt	Tự nguyện	tùy tâm	200000.00	f
\.


--
-- Data for Name: households; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.households (household_id, household_code, apartment_id, owner_resident_id, date_issued, status) FROM stdin;
1	HK-P101	1	1	2023-01-15	ACTIVE
2	HK-P102	2	4	2023-02-10	ACTIVE
3	HK-P103	3	8	2023-03-05	ACTIVE
4	HK-P104	4	10	2023-03-20	ACTIVE
5	HK-P201	5	13	2023-04-12	ACTIVE
6	HK-P202	6	16	2023-05-01	ACTIVE
7	HK-P203	7	19	2023-05-18	ACTIVE
8	HK-P204	8	20	2023-06-08	ACTIVE
9	HK-P301	9	24	2023-07-02	ACTIVE
10	HK-P302	10	26	2023-07-22	ACTIVE
11	HK-P303	11	29	2023-08-11	ACTIVE
12	HK-P304	12	31	2023-09-05	ACTIVE
13	HK-P401	13	35	2023-09-25	ACTIVE
14	HK-P402	14	37	2023-10-14	ACTIVE
15	HK-P403	15	40	2023-11-03	ACTIVE
16	HK-P404	16	42	2023-12-01	ACTIVE
17	HK-P501	17	45	2024-01-10	ACTIVE
18	HK-P502	18	47	2024-02-15	ACTIVE
19	HK-P503	19	50	2024-03-01	ACTIVE
20	HK-P504	20	52	2024-04-10	ACTIVE
21	HK-P604	24	54	2024-05-05	ACTIVE
\.


--
-- Data for Name: payment_receipts; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.payment_receipts (receipt_id, receipt_code, bill_id, collector_user_id, amount_paid, payment_method, payment_date, notes) FROM stdin;
1	BL-202609-001	1	2	1696000.00	Chuyển khoản	2026-09-10	Thanh toán qua chuyển khoản Vietcombank
2	BL-202609-002	2	4	3290000.00	Tiền mặt	2026-09-12	Thu tiền mặt tại quầy ban quản lý
3	BL-202609-003	3	2	1455000.00	Chuyển khoản	2026-09-15	Cư dân chuyển khoản ngân hàng
4	BL-202610-001	4	2	1698500.00	Chuyển khoản	2026-10-05	Hộ P101 thanh toán toàn bộ qua QR VietQR
5	BL-202610-002	5	4	3395000.00	Ví điện tử	2026-10-08	Hộ P102 thanh toán qua VNPay-QR
6	BL-202610-003	7	2	2000000.00	Tiền mặt	2026-10-10	Hộ P104 nộp trước 2.000.000 đ, hẹn cuối tháng nộp nốt
7	BL-202610-004	9	2	3295000.00	Chuyển khoản	2026-10-12	Hộ P202 chuyển khoản Techcombank
8	BL-202610-005	11	4	1775000.00	Thẻ ngân hàng	2026-10-14	Hộ P301 quẹt thẻ POS tại văn phòng BQL
9	BL-202610-006	12	2	3000000.00	Chuyển khoản	2026-10-15	Hộ P304 nộp đợt 1 qua MBBank
\.


--
-- Data for Name: residents; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.residents (resident_id, household_id, full_name, dob, gender, id_card, relation_with_owner, phone, hometown, occupation, status) FROM stdin;
1	1	Nguyễn Văn An	1980-05-12	Nam	001080001111	Chủ hộ	0912345001	Hà Nội	Kỹ sư xây dựng	Thường trú
2	1	Trần Thị Mai	1984-08-20	Nữ	001184001112	Vợ	0912345002	Hải Phòng	Giáo viên THPT	Thường trú
3	1	Nguyễn Minh Khôi	2010-11-15	Nam	\N	Con trai	\N	Hà Nội	Học sinh	Thường trú
4	2	Phạm Quốc Bảo	1975-03-25	Nam	034075002221	Chủ hộ	0988111221	Thái Bình	Bác sĩ đa khoa	Thường trú
5	2	Lê Thu Hương	1979-09-14	Nữ	034179002222	Vợ	0988111222	Nam Định	Dược sĩ	Thường trú
6	2	Phạm Hoàng Nam	2005-04-02	Nam	034205002223	Con trai	0988111223	Hà Nội	Sinh viên ĐHBK	Thường trú
7	2	Phạm Ngọc Linh	2012-07-19	Nữ	\N	Con gái	\N	Hà Nội	Học sinh	Thường trú
8	3	Hoàng Đình Trọng	1992-12-01	Nam	026092003331	Chủ hộ	0977333001	Bắc Ninh	Lập trình viên Java	Thường trú
9	3	Đỗ Mỹ Duyên	1995-06-18	Nữ	026195003332	Vợ	0977333002	Bắc Giang	Thiết kế đồ họa	Thường trú
10	4	Vũ Đức Thành	1968-02-14	Nam	015068004441	Chủ hộ	0903444001	Thanh Hóa	Kinh doanh tự do	Thường trú
11	4	Bùi Thị Dung	1972-10-09	Nữ	015172004442	Vợ	0903444002	Nghệ An	Kế toán trưởng	Thường trú
12	4	Vũ Đức Thịnh	1998-05-30	Nam	015098004443	Con trai	0903444003	Hà Nội	Kiến trúc sư	Thường trú
13	5	Đặng Quang Thắng	1985-07-08	Nam	001085005551	Chủ hộ	0934555001	Hà Nội	Chuyên viên ngân hàng	Thường trú
14	5	Lương Khánh Vy	1989-01-22	Nữ	001189005552	Vợ	0934555002	Vĩnh Phúc	Nhân viên văn phòng	Thường trú
15	5	Đặng Bảo Châu	2016-09-05	Nữ	\N	Con gái	\N	Hà Nội	Học sinh mầm non	Thường trú
16	6	Dương Văn Tuấn	1982-04-17	Nam	030082006661	Chủ hộ	0945666001	Hải Dương	Giám đốc điều hành	Thường trú
17	6	Nguyễn Bích Ngọc	1986-11-28	Nữ	030186006662	Vợ	0945666002	Hà Nội	Trưởng phòng nhân sự	Thường trú
18	6	Dương Gia Hưng	2014-03-12	Nam	\N	Con trai	\N	Hà Nội	Học sinh tiểu học	Thường trú
19	7	Chu Cẩm Vân	1996-08-15	Nữ	001196007771	Chủ hộ	0967777001	Hà Nội	Chuyên viên Marketing	Thường trú
20	8	Trịnh Công Định	1970-01-05	Nam	036070008881	Chủ hộ	0918888001	Nam Định	Luật sư	Thường trú
21	8	Hà Thị Phương	1974-06-24	Nữ	036174008882	Vợ	0918888002	Ninh Bình	Giáo viên ngoại ngữ	Thường trú
22	8	Trịnh Tuấn Kiệt	2001-08-30	Nam	036201008883	Con trai	0918888003	Hà Nội	Sinh viên FTU	Thường trú
23	8	Trịnh Thảo Nhi	2008-12-11	Nữ	036308008884	Con gái	0918888004	Hà Nội	Học sinh THCS	Thường trú
24	9	Tạ Quang Dũng	1988-10-10	Nam	001088009991	Chủ hộ	0989999001	Hà Nội	Kỹ sư điện toán	Thường trú
25	9	Phạm Quỳnh Anh	1991-03-03	Nữ	001191009992	Vợ	0989999002	Hà Nam	Biên tập viên truyền hình	Thường trú
26	10	Phan Văn Hậu	1983-05-19	Nam	038083010101	Chủ hộ	0971010001	Thanh Hóa	Cán bộ công chức	Thường trú
27	10	Mai Lan Phương	1987-12-25	Nữ	038187010102	Vợ	0971010002	Hà Tĩnh	Bác sĩ nhi khoa	Thường trú
28	10	Phan Nhật Minh	2015-02-14	Nam	\N	Con trai	\N	Hà Nội	Học sinh	Thường trú
29	11	Lý Quốc Cường	1990-09-09	Nam	001090011111	Chủ hộ	0921111001	Hà Nội	Nhiếp ảnh gia	Thường trú
30	11	Vương Thúy Nga	1993-04-16	Nữ	001193011112	Vợ	0921111002	Hải Phòng	Kinh doanh online	Thường trú
31	12	Đào Tiến Đạt	1965-11-20	Nam	001065012121	Chủ hộ	0903121001	Hà Nội	Giảng viên đại học	Thường trú
32	12	Nguyễn Thanh Hà	1968-07-15	Nữ	001168012122	Vợ	0903121002	Hà Nội	Nghiên cứu viên	Thường trú
33	12	Đào Anh Dũng	1995-10-08	Nam	001095012123	Con trai	0903121003	Hà Nội	Kỹ sư AI	Thường trú
34	12	Đào Thu Thảo	2000-01-20	Nữ	001100012124	Con gái	0903121004	Hà Nội	Sinh viên	Thường trú
35	13	Lâm Hải Nam	1987-03-31	Nam	022087013131	Chủ hộ	0914131001	Quảng Ninh	Kiểm toán viên	Thường trú
36	13	Tô Kim Yến	1990-12-05	Nữ	022190013132	Vợ	0914131002	Lạng Sơn	Ngân hàng	Thường trú
37	14	Nghiêm Xuân Khải	1978-08-18	Nam	001078014141	Chủ hộ	0985141001	Hà Nội	Chuyên gia tài chính	Thường trú
38	14	Trần Minh Tâm	1981-02-27	Nữ	001181014142	Vợ	0985141002	Phú Thọ	Giáo viên	Thường trú
39	14	Nghiêm Xuân Bách	2007-06-14	Nam	001207014143	Con trai	0985141003	Hà Nội	Học sinh THPT	Thường trú
40	15	Trương Gia Bình	1994-01-11	Nam	024094015151	Chủ hộ	0976151001	Bắc Kạn	Kỹ sư dữ liệu	Thường trú
41	15	Cao Thị Mỹ Hạnh	1996-05-23	Nữ	024196015152	Vợ	0976151002	Thái Nguyên	Kế toán	Thường trú
42	16	Vương Hồng Phong	1976-10-30	Nam	001076016161	Chủ hộ	0937161001	Hà Nội	Doanh nhân	Thường trú
43	16	Đoàn Thị Minh Nguyệt	1980-04-12	Nữ	001180016162	Vợ	0937161002	Hà Nội	Bác sĩ thẩm mỹ	Thường trú
44	16	Vương Gia Bảo	2011-09-09	Nam	\N	Con trai	\N	Hà Nội	Học sinh	Thường trú
45	17	Lê Văn Cảnh	1955-06-15	Nam	001055017171	Chủ hộ	0912171001	Hà Nội	Cán bộ hưu trí	Thường trú
46	17	Vũ Thị Mùi	1958-09-20	Nữ	001158017172	Vợ	0912171002	Hà Tây	Cán bộ hưu trí	Thường trú
47	18	Đinh Viết Sang	1981-12-14	Nam	037081018181	Chủ hộ	0988181001	Ninh Bình	Kỹ sư ô tô	Thường trú
48	18	Tạ Thùy Linh	1985-07-29	Nữ	037185018182	Vợ	0988181002	Nam Định	Chuyên viên đối ngoại	Thường trú
49	18	Đinh Viết Khôi	2013-11-03	Nam	\N	Con trai	\N	Hà Nội	Học sinh tiểu học	Thường trú
50	19	Bùi Thế Hiển	1991-08-08	Nam	001091019191	Chủ hộ	0949191001	Hà Nội	Kiến trúc sư	Thường trú
51	19	Lê Thu Trang	1993-10-10	Nữ	001193019192	Vợ	0949191002	Hưng Yên	Thiết kế thời trang	Thường trú
52	20	Vũ Đình Toàn	1973-04-05	Nam	001073020201	Chủ hộ	0904202001	Hà Nội	Tổng Giám đốc	Thường trú
53	20	Phạm Kiều Loan	1977-08-16	Nữ	001177020202	Vợ	0904202002	Hải Phòng	Giám đốc tài chính	Thường trú
54	21	Nguyễn Hữu Đạt	1986-03-21	Nam	040086021211	Chủ hộ	0915212001	Nghệ An	Kỹ sư giải pháp	Thường trú
55	21	Nguyễn Hữu Kiên	2003-09-12	Nam	040203021212	Em trai	0915212002	Nghệ An	Sinh viên đại học	Tạm trú
\.


--
-- Data for Name: users; Type: TABLE DATA; Schema: public; Owner: postgres
--

COPY public.users (user_id, username, password_hash, full_name, role, status, created_at) FROM stdin;
1	admin	$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2	Hoàng Minh Phú (Admin)	ADMIN	ACTIVE	2026-12-21 00:22:59.634744
2	ketoan01	$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2	Lê Khánh Đạt (Kế toán)	ACCOUNTANT	ACTIVE	2026-12-21 00:22:59.634744
3	quanly01	$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2	Nguyễn Mạnh Cường (BQL)	MANAGER	ACTIVE	2026-12-21 00:22:59.634744
4	thungan01	$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2	Trần Văn Chiến (Thu ngân)	ACCOUNTANT	ACTIVE	2026-12-21 00:22:59.634744
5	ketoan02	$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2	Đặng Nô Lub (Kế toán)	ACCOUNTANT	ACTIVE	2026-12-21 00:22:59.634744
\.


--
-- Name: apartments_apartment_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.apartments_apartment_id_seq', 24, true);


--
-- Name: bill_details_detail_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.bill_details_detail_id_seq', 43, true);


--
-- Name: bills_bill_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.bills_bill_id_seq', 13, true);


--
-- Name: demographic_changes_change_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.demographic_changes_change_id_seq', 3, true);


--
-- Name: fee_periods_fee_period_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.fee_periods_fee_period_id_seq', 3, true);


--
-- Name: fee_types_fee_type_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.fee_types_fee_type_id_seq', 12, true);


--
-- Name: households_household_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.households_household_id_seq', 21, true);


--
-- Name: payment_receipts_receipt_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.payment_receipts_receipt_id_seq', 9, true);


--
-- Name: residents_resident_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.residents_resident_id_seq', 55, true);


--
-- Name: users_user_id_seq; Type: SEQUENCE SET; Schema: public; Owner: postgres
--

SELECT pg_catalog.setval('public.users_user_id_seq', 5, true);


--
-- Name: apartments apartments_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.apartments
    ADD CONSTRAINT apartments_pkey PRIMARY KEY (apartment_id);


--
-- Name: apartments apartments_room_number_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.apartments
    ADD CONSTRAINT apartments_room_number_key UNIQUE (room_number);


--
-- Name: bill_details bill_details_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bill_details
    ADD CONSTRAINT bill_details_pkey PRIMARY KEY (detail_id);


--
-- Name: bills bills_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bills
    ADD CONSTRAINT bills_pkey PRIMARY KEY (bill_id);


--
-- Name: demographic_changes demographic_changes_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.demographic_changes
    ADD CONSTRAINT demographic_changes_pkey PRIMARY KEY (change_id);


--
-- Name: fee_periods fee_periods_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_periods
    ADD CONSTRAINT fee_periods_pkey PRIMARY KEY (fee_period_id);


--
-- Name: fee_types fee_types_fee_code_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_types
    ADD CONSTRAINT fee_types_fee_code_key UNIQUE (fee_code);


--
-- Name: fee_types fee_types_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_types
    ADD CONSTRAINT fee_types_pkey PRIMARY KEY (fee_type_id);


--
-- Name: households households_household_code_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.households
    ADD CONSTRAINT households_household_code_key UNIQUE (household_code);


--
-- Name: households households_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.households
    ADD CONSTRAINT households_pkey PRIMARY KEY (household_id);


--
-- Name: payment_receipts payment_receipts_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_receipts
    ADD CONSTRAINT payment_receipts_pkey PRIMARY KEY (receipt_id);


--
-- Name: payment_receipts payment_receipts_receipt_code_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_receipts
    ADD CONSTRAINT payment_receipts_receipt_code_key UNIQUE (receipt_code);


--
-- Name: residents residents_id_card_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.residents
    ADD CONSTRAINT residents_id_card_key UNIQUE (id_card);


--
-- Name: residents residents_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.residents
    ADD CONSTRAINT residents_pkey PRIMARY KEY (resident_id);


--
-- Name: bills uq_bills_apartment_period; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bills
    ADD CONSTRAINT uq_bills_apartment_period UNIQUE (apartment_id, fee_period_id);


--
-- Name: fee_periods uq_fee_period_month_year; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.fee_periods
    ADD CONSTRAINT uq_fee_period_month_year UNIQUE (month, year);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (user_id);


--
-- Name: users users_username_key; Type: CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_username_key UNIQUE (username);


--
-- Name: idx_apartments_floor; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_apartments_floor ON public.apartments USING btree (floor);


--
-- Name: idx_bill_details_bill_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_bill_details_bill_id ON public.bill_details USING btree (bill_id);


--
-- Name: idx_bills_apartment_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_bills_apartment_id ON public.bills USING btree (apartment_id);


--
-- Name: idx_bills_fee_period_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_bills_fee_period_id ON public.bills USING btree (fee_period_id);


--
-- Name: idx_bills_payment_status; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_bills_payment_status ON public.bills USING btree (payment_status);


--
-- Name: idx_changes_resident_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_changes_resident_id ON public.demographic_changes USING btree (resident_id);


--
-- Name: idx_households_apartment_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_households_apartment_id ON public.households USING btree (apartment_id);


--
-- Name: idx_receipts_bill_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_receipts_bill_id ON public.payment_receipts USING btree (bill_id);


--
-- Name: idx_receipts_date; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_receipts_date ON public.payment_receipts USING btree (payment_date);


--
-- Name: idx_residents_full_name; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_residents_full_name ON public.residents USING btree (full_name);


--
-- Name: idx_residents_household_id; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_residents_household_id ON public.residents USING btree (household_id);


--
-- Name: idx_residents_id_card; Type: INDEX; Schema: public; Owner: postgres
--

CREATE INDEX idx_residents_id_card ON public.residents USING btree (id_card);


--
-- Name: bills fk_bills_apartment; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bills
    ADD CONSTRAINT fk_bills_apartment FOREIGN KEY (apartment_id) REFERENCES public.apartments(apartment_id) ON DELETE RESTRICT;


--
-- Name: bills fk_bills_period; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bills
    ADD CONSTRAINT fk_bills_period FOREIGN KEY (fee_period_id) REFERENCES public.fee_periods(fee_period_id) ON DELETE RESTRICT;


--
-- Name: demographic_changes fk_changes_household; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.demographic_changes
    ADD CONSTRAINT fk_changes_household FOREIGN KEY (household_id) REFERENCES public.households(household_id) ON DELETE CASCADE;


--
-- Name: demographic_changes fk_changes_resident; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.demographic_changes
    ADD CONSTRAINT fk_changes_resident FOREIGN KEY (resident_id) REFERENCES public.residents(resident_id) ON DELETE CASCADE;


--
-- Name: bill_details fk_details_bill; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bill_details
    ADD CONSTRAINT fk_details_bill FOREIGN KEY (bill_id) REFERENCES public.bills(bill_id) ON DELETE CASCADE;


--
-- Name: bill_details fk_details_fee_type; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.bill_details
    ADD CONSTRAINT fk_details_fee_type FOREIGN KEY (fee_type_id) REFERENCES public.fee_types(fee_type_id) ON DELETE RESTRICT;


--
-- Name: households fk_households_apartment; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.households
    ADD CONSTRAINT fk_households_apartment FOREIGN KEY (apartment_id) REFERENCES public.apartments(apartment_id) ON DELETE RESTRICT;


--
-- Name: households fk_households_owner; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.households
    ADD CONSTRAINT fk_households_owner FOREIGN KEY (owner_resident_id) REFERENCES public.residents(resident_id) ON DELETE SET NULL;


--
-- Name: payment_receipts fk_receipts_bill; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_receipts
    ADD CONSTRAINT fk_receipts_bill FOREIGN KEY (bill_id) REFERENCES public.bills(bill_id) ON DELETE RESTRICT;


--
-- Name: payment_receipts fk_receipts_collector; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.payment_receipts
    ADD CONSTRAINT fk_receipts_collector FOREIGN KEY (collector_user_id) REFERENCES public.users(user_id) ON DELETE RESTRICT;


--
-- Name: residents fk_residents_household; Type: FK CONSTRAINT; Schema: public; Owner: postgres
--

ALTER TABLE ONLY public.residents
    ADD CONSTRAINT fk_residents_household FOREIGN KEY (household_id) REFERENCES public.households(household_id) ON DELETE RESTRICT;


--
-- PostgreSQL database dump complete
--

\unrestrict ijuHi7XEgxuNpeXSIdFT9ll08nONiBOEFzcLinEhVBzN48ZZ69a2EMN6lTJw3UG

