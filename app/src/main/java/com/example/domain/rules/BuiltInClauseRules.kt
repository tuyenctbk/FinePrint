package com.example.domain.rules

import com.example.domain.model.FindingSeverity

internal data class ClauseRule(
    val id: String,
    val title: String,
    val category: String,
    val severity: FindingSeverity,
    val pattern: Regex,
    val plainEnglish: String,
    val whyItMatters: String,
    val pushback: String
)

internal object BuiltInClauseRules {

    val rules: List<ClauseRule> = listOf(
        // --- Auto-Renewal & Cancellation Traps ---
        ClauseRule(
            id = "rule_auto_renewal",
            title = "Automatic Renewal / Evergreen Lock-In",
            category = "Auto-Renewal",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(automatically\s+renew|auto-?renew|evergreen|renew\s+for\s+(?:an\s+additional|successive)\s+(?:year|12\s+months|term))"""),
            plainEnglish = "This contract silently rolls over into a new full commitment period unless you actively cancel before a strict cutoff.",
            whyItMatters = "Missing the cancellation window can lock you into another full year of payments with no easy exit.",
            pushback = "Could we change the renewal clause so the agreement transitions to month-to-month after the initial term, or requires written confirmation before renewing?"
        ),
        ClauseRule(
            id = "rule_certified_mail_cancel",
            title = "High-Friction Cancellation Barrier",
            category = "Cancellation Trap",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(certified\s+mail|registered\s+mail|in\s+person\s+at\s+the\s+(?:club|facility|office)|notarized\s+(?:letter|notice)|physical\s+letter\s+only)"""),
            plainEnglish = "You are barred from canceling online or by email—you must mail a certified letter or cancel in person.",
            whyItMatters = "Paper-only cancellation hoops make opting out slow and easy to miss before a deadline.",
            pushback = "Please confirm in writing that email cancellation to your support address will be accepted as valid written notice."
        ),
        ClauseRule(
            id = "rule_narrow_cancel_window",
            title = "Long Advance Notice Requirement (45–90+ Days)",
            category = "Cancellation Trap",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)\b(?:45|60|90|120)[\s-]+days?\s+(?:prior\s+)?(?:written\s+)?notice\b"""),
            plainEnglish = "Requires 45 to 120+ days of advance written notice before you can exit or avoid renewal.",
            whyItMatters = "Most people decide whether to move or cancel 30 days ahead—longer windows easily catch you off guard.",
            pushback = "Can we shorten the required written notice period to 30 days?"
        ),
        ClauseRule(
            id = "rule_unilateral_termination_no_refund",
            title = "One-Sided Termination Without Refund",
            category = "Asymmetric Exit",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(terminate\s+(?:this\s+agreement\s+)?at\s+any\s+time\s+without\s+cause.{0,50}(?:no\s+refund|without\s+liability)|no\s+refunds?\s+under\s+any\s+circumstances)"""),
            plainEnglish = "They can cancel on you anytime for any reason while keeping money you already paid.",
            whyItMatters = "Creates a one-way commitment where they have total flexibility and you bear all cancellation risk.",
            pushback = "If the agreement is terminated without cause by your side, please include a pro-rated refund for unused prepaid services or payment for work completed to date."
        ),
        ClauseRule(
            id = "rule_early_termination_penalty",
            title = "Steep Early Termination / Liquidated Damages",
            category = "Exit Penalty",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(early\s+termination\s+fee|liquidated\s+damages|remaining\s+balance\s+of\s+the\s+(?:contract|term|lease)|accelerate(?:d)?\s+(?:all\s+)?remaining\s+(?:rent|payments)|buyout\s+fee)"""),
            plainEnglish = "Ending the contract early triggers a heavy lump-sum penalty or requires paying all remaining months at once.",
            whyItMatters = "Even if your circumstances change (job move, health issue, service failure), exiting could cost hundreds or thousands of dollars.",
            pushback = "Can we cap the early termination fee (for example, at one month's fee) and include penalty-free exit exceptions for relocation or medical hardship?"
        ),
        ClauseRule(
            id = "rule_trial_auto_convert",
            title = "Free Trial Silent Auto-Conversion",
            category = "Auto-Renewal",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(free\s+trial.{0,60}(?:automatically\s+convert|charged|billed)|after\s+the\s+trial\s+period.{0,40}(?:full\s+price|automatically\s+billed))"""),
            plainEnglish = "Your free or promo trial automatically turns into a full-price paid plan unless canceled beforehand.",
            whyItMatters = "Often triggers a large annual charge on day 8 or day 15 with no reminder.",
            pushback = "Please confirm whether a reminder email is sent before the trial converts, and note the exact cancellation cutoff date."
        ),

        // --- Hidden Fees & Pricing Power ---
        ClauseRule(
            id = "rule_unilateral_price_hike",
            title = "Unilateral Fee or Term Modification",
            category = "Hidden Fees",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(reserve(?:s)?\s+the\s+right\s+to\s+(?:increase|modify|change|adjust)\s+(?:fees|dues|rates|prices|terms)|at\s+(?:its|our|landlord's)\s+sole\s+discretion.{0,50}(?:fee|price|rate|rent|charge))"""),
            plainEnglish = "The other party can raise your price or change the rules on their own without needing your agreement.",
            whyItMatters = "Your locked-in rate isn't actually protected if they can add new surcharges or raise dues mid-term.",
            pushback = "Could we lock the current rate for the full initial term and specify that any future fee change gives me the right to cancel penalty-free?"
        ),
        ClauseRule(
            id = "rule_non_refundable_fees",
            title = "Non-Refundable & Junk Administrative Fees",
            category = "Hidden Fees",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(non-?refundable\s+(?:fee|deposit|initiation|administrative|processing)|annual\s+enhancement\s+fee|mandatory\s+cleaning\s+fee|convenience\s+fee|amenity\s+fee)"""),
            plainEnglish = "Includes upfront or recurring non-refundable surcharges on top of the headline price.",
            whyItMatters = "Hidden annual or move-out fees quietly inflate the true cost and cannot be recovered even if you cancel quickly.",
            pushback = "Could you clarify what this non-refundable fee covers and whether it can be waived or credited toward my balance?"
        ),
        ClauseRule(
            id = "rule_automatic_debit_ach",
            title = "Irrevocable Auto-Debit / ACH Bank Access",
            category = "Payment Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(pre-?authorized\s+(?:ach|debit|electronic\s+funds)|direct\s+debit\s+from\s+(?:your|member's)\s+bank|irrevocable\s+authorization\s+to\s+charge)"""),
            plainEnglish = "Grants ongoing permission to pull funds directly from your bank account automatically.",
            whyItMatters = "Bank ACH withdrawals are much harder to dispute or stop than credit card charges if a billing error occurs.",
            pushback = "Can I pay via credit card or manual invoice instead of irrevocable ACH auto-debit?"
        ),
        ClauseRule(
            id = "rule_excessive_late_fee",
            title = "Steep Late Payment Penalty or Daily Accrual",
            category = "Hidden Fees",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(late\s+fee\s+of\s+(?:\$?\d{2,}|10%|12%|15%|18%|20%)|per\s+day\s+(?:late|until\s+paid)|collection\s+costs\s+and\s+attorney)"""),
            plainEnglish = "Applies aggressive late penalties, daily fees, or collection costs immediately after a missed due date.",
            whyItMatters = "A single accidental 2-day banking delay can snowball into hundreds of dollars in compounding penalties.",
            pushback = "Could we include a 5-day grace period before any late fee applies and cap total late penalties to a reasonable flat rate?"
        ),
        ClauseRule(
            id = "rule_negative_option_addon",
            title = "Bundled Add-On / Optional Insurance Fee",
            category = "Hidden Fees",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(unless\s+you\s+opt[\s-]out|automatically\s+enrolled\s+in|damage\s+waiver\s+program|tenant\s+benefits\s+package|mandatory\s+valet\s+trash)"""),
            plainEnglish = "Bundles extra paid packages or insurance automatically unless you actively opt out.",
            whyItMatters = "Quietly adds $25–$100/month on top of the advertised base rate.",
            pushback = "Please remove any optional add-on packages or confirm how I can opt out before the contract starts."
        ),
        ClauseRule(
            id = "rule_price_escalation_clause",
            title = "Automatic Annual Price Escalator",
            category = "Hidden Fees",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(annual(?:ly)?\s+increase\s+by\s+\d+(?:\.\d+)?%|automatic\s+(?:rent|rate|price)\s+escalation|cpi\s+plus\s+\d+%)"""),
            plainEnglish = "Automatically bumps your recurring rate up every year by a fixed percentage or formula.",
            whyItMatters = "Multi-year costs grow meaningfully higher than the headline year-one rate.",
            pushback = "Can we cap any annual increase at 3% or require mutual review prior to renewal?"
        ),
        ClauseRule(
            id = "rule_minimum_spend_commitment",
            title = "Minimum Purchase / Volume Commitment",
            category = "Lock-In",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(minimum\s+(?:annual\s+)?(?:spend|commitment|purchase|guarantee)|shortfall\s+fee|take[\s-]or[\s-]pay)"""),
            plainEnglish = "Commits you to pay for a minimum amount even if you don't end up using it.",
            whyItMatters = "If demand slows down, you still owe the shortfall fee for unused capacity.",
            pushback = "Can we remove the minimum shortfall penalty or reduce it during the first 90 days?"
        ),

        // --- Lease, Housing & Property Traps ---
        ClauseRule(
            id = "rule_landlord_entry_repairs",
            title = "Unrestricted Entry or Tenant Repair Shifting",
            category = "Lease Risk",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(enter\s+(?:the\s+)?premises\s+at\s+any\s+time\s+without\s+notice|tenant\s+(?:is|shall\s+be)\s+(?:solely\s+)?responsible\s+for\s+(?:all\s+)?(?:structural|hvac|plumbing|appliance|major)\s+repairs|as[\s-]is\s+condition\s+with\s+no\s+warranty)"""),
            plainEnglish = "Allows entry without advance notice or forces the tenant to pay for major building/appliance repairs.",
            whyItMatters = "Major systems (HVAC, plumbing, roof) are normally the landlord's obligation, and unannounced entry infringes quiet enjoyment.",
            pushback = "Please update the lease to require at least 24 hours' written notice for non-emergency entry and confirm the landlord covers major appliance and structural repairs."
        ),
        ClauseRule(
            id = "rule_deposit_forfeiture",
            title = "Automatic Security Deposit Forfeiture",
            category = "Deposit Risk",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(security\s+deposit\s+(?:shall\s+be\s+)?(?:automatically\s+)?forfeited|retain\s+the\s+entire\s+deposit|deduct\s+normal\s+wear\s+and\s+tear)"""),
            plainEnglish = "Allows the landlord to keep your entire security deposit automatically or charge you for normal wear and tear.",
            whyItMatters = "Security deposits should only cover documented damage beyond normal wear and tear, with an itemized receipt.",
            pushback = "Could we amend this so deposit deductions require an itemized list of damages beyond ordinary wear and tear, with the remainder returned within 30 days?"
        ),
        ClauseRule(
            id = "rule_no_subletting_guest_ban",
            title = "Strict Guest Cap / Subletting Ban",
            category = "Lease Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(no\s+sublet(?:ting)?|assignment\s+or\s+subletting\s+(?:is\s+)?strictly\s+prohibited|guest(?:s)?\s+(?:may\s+not\s+)?stay(?:ing)?\s+(?:more\s+than|over)\s+\d+\s+days)"""),
            plainEnglish = "Strictly prohibits subletting or penalizes overnight guests staying past a short cap.",
            whyItMatters = "Limits flexibility if you travel for work or need to host family or transfer your lease.",
            pushback = "Could we add that subletting or lease assignment won't be unreasonably withheld with landlord approval?"
        ),
        ClauseRule(
            id = "rule_holdover_double_rent",
            title = "Punitive Holdover Rent Multiplier (150%–200%)",
            category = "Lease Risk",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(holdover\s+(?:tenant|rent).{0,60}(?:150%|200%|double\s+rent|two\s+times)|double\s+the\s+monthly\s+rent)"""),
            plainEnglish = "Staying even briefly past move-out day triggers 150% to 200% daily/monthly rent.",
            whyItMatters = "A brief moving delay could double your housing bill for an entire month.",
            pushback = "Can we prorate holdover rent on a daily basis at 100–125% instead of a full double-month penalty?"
        ),
        ClauseRule(
            id = "rule_joint_several_liability",
            title = "Joint & Several Roommate Liability",
            category = "Lease Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(jointly\s+and\s+severally\s+liable)"""),
            plainEnglish = "Each signer is legally responsible for 100% of the total rent and damages—not just their share.",
            whyItMatters = "If a roommate stops paying or leaves early, the landlord can collect the full balance from you alone.",
            pushback = "Ask for individual leases per room, or put a written roommate agreement in place before signing."
        ),

        // --- Freelance, IP & Contractor Traps ---
        ClauseRule(
            id = "rule_perpetual_ip_buyout",
            title = "Broad / Perpetual Intellectual Property Assignment",
            category = "IP Rights",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(work\s+made\s+for\s+hire|irrevocable,?\s+perpetual,?\s+worldwide|all\s+right,?\s+title,?\s+and\s+interest.{0,60}(?:intellectual\s+property|inventions|pre-?existing|tools|background))"""),
            plainEnglish = "You transfer sweeping ownership of your work—and potentially reusable code, templates, or side projects—forever.",
            whyItMatters = "If pre-existing tools or unpaid work aren't carved out, you could lose the right to reuse your own libraries or lose IP before getting paid.",
            pushback = "Let's clarify that IP transfers only upon full payment, and add a carve-out retaining ownership of my pre-existing tools, libraries, and general know-how."
        ),
        ClauseRule(
            id = "rule_delayed_payment",
            title = "Delayed or Conditional Payment Terms",
            category = "Payment Risk",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(net\s*(?:60|75|90|120)|pay[\s-]+when[\s-]+paid|paid\s+only\s+upon\s+(?:client's\s+)?receipt\s+of\s+funds|sole\s+satisfaction\s+prior\s+to\s+payment)"""),
            plainEnglish = "Payment is delayed 60–90+ days or tied to subjective approval / third-party payouts.",
            whyItMatters = "You carry all the cash-flow risk and could go unpaid even after delivering the work on time.",
            pushback = "Could we adjust payment terms to Net-15 or Net-30 with objective acceptance criteria and an automatic approval window of 5 business days?"
        ),
        ClauseRule(
            id = "rule_unpaid_revisions",
            title = "Unlimited Revisions / Scope Creep Trap",
            category = "Scope Creep",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(unlimited\s+revisions|additional\s+work\s+as\s+requested\s+at\s+no\s+extra\s+cost|any\s+other\s+duties\s+assigned\s+without\s+additional\s+compensation)"""),
            plainEnglish = "Commits you to endless edits or extra tasks for the same flat fee.",
            whyItMatters = "Without a cap on revisions, a fixed-price project can double in hours while cutting your effective hourly rate in half.",
            pushback = "Let's specify that the fee includes two rounds of consolidated revisions, with additional changes billed at an agreed hourly rate."
        ),
        ClauseRule(
            id = "rule_exclusivity_lockout",
            title = "Client Exclusivity Restriction",
            category = "Career / Business Lock",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(exclusive\s+services|shall\s+work\s+exclusively\s+for|prohibited\s+from\s+accepting\s+other\s+clients|exclusivity\s+period)"""),
            plainEnglish = "Stops you from taking on other clients while working on this engagement.",
            whyItMatters = "Severe income risk for freelancers unless the client is paying a full-time retainer.",
            pushback = "As an independent contractor, I need to remain free to serve non-competing clients during the project."
        ),
        ClauseRule(
            id = "rule_portfolio_ban",
            title = "No Portfolio / Case Study Display Right",
            category = "IP Rights",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(may\s+not\s+(?:display|reference|use).{0,45}(?:portfolio|case\s+study|marketing)|never\s+publicly\s+identify\s+client)"""),
            plainEnglish = "Blocks you from showing completed work in your portfolio or naming the client after launch.",
            whyItMatters = "Makes it harder to win future freelance work using your best projects.",
            pushback = "After public launch, may I show high-level visuals in my portfolio without disclosing confidential business metrics?"
        ),
        ClauseRule(
            id = "rule_moral_rights_waiver",
            title = "Moral Rights / Attribution Waiver",
            category = "IP Rights",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(waive(?:s)?\s+(?:all\s+)?moral\s+rights|right\s+of\s+attribution|without\s+credit\s+or\s+attribution)"""),
            plainEnglish = "You waive the right to be credited as the creator or object to altered versions of your work.",
            whyItMatters = "Prevents attribution and allows unlimited editing of creative work under your name.",
            pushback = "If attribution is waived, please ensure my name cannot be attached to modified versions without my approval."
        ),
        ClauseRule(
            id = "rule_right_to_setoff",
            title = "Unilateral Invoice Offset / Withholding",
            category = "Payment Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(right\s+of\s+set-?off|deduct\s+or\s+withhold\s+(?:any\s+)?amounts\s+from\s+(?:invoices|payments)|offset\s+against\s+any\s+pending\s+invoice)"""),
            plainEnglish = "Allows the client to subtract disputed claims directly from your pending paychecks or invoices.",
            whyItMatters = "Creates sudden cash-flow shortfalls before any dispute is fairly verified.",
            pushback = "Could we require undisputed invoice amounts to be paid on time, with any offset limited to mutually agreed amounts?"
        ),

        // --- Employment, HR & Career Traps ---
        ClauseRule(
            id = "rule_non_compete",
            title = "Restrictive Non-Compete / Non-Solicitation",
            category = "Career / Business Lock",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(non-?compete|shall\s+not\s+(?:directly\s+or\s+indirectly\s+)?(?:engage|work|compete|provide\s+services).{0,60}(?:months|years|competitor|similar\s+business))"""),
            plainEnglish = "Restricts who you can work for or take on as a client after this agreement ends.",
            whyItMatters = "Overbroad non-competes can block your primary income stream for months or years after leaving.",
            pushback = "Please remove or narrowly tailor the non-compete restriction; a standard confidentiality clause already protects your proprietary information."
        ),
        ClauseRule(
            id = "rule_bonus_clawback",
            title = "Signing Bonus / Relocation / Training Clawback",
            category = "Employment Risk",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(repay\s+(?:the\s+)?(?:entire|100%|full).{0,40}(?:signing\s+bonus|relocation|tuition|training)|clawback|training\s+repayment\s+agreement)"""),
            plainEnglish = "Forces you to repay signing bonuses, relocation funds, or training costs if you leave early.",
            whyItMatters = "Check whether repayment is prorated monthly and whether it applies if *they* lay you off.",
            pushback = "Could we confirm that any repayment obligation is waived if employment ends without cause, and prorated monthly?"
        ),
        ClauseRule(
            id = "rule_overbroad_moonlighting",
            title = "Broad Outside-Work / Side-Project Ownership",
            category = "IP Rights",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(inventions\s+conceived.{0,60}(?:on\s+your\s+own\s+time|personal\s+time)|prior\s+written\s+consent.{0,45}(?:outside\s+employment|side\s+project|moonlight))"""),
            plainEnglish = "Employer restricts side projects or claims inventions made even outside regular work hours.",
            whyItMatters = "Open-source work, indie apps, or personal hobbies could accidentally become company property.",
            pushback = "Can we explicitly carve out unrelated personal projects built on my own time using personal equipment?"
        ),
        ClauseRule(
            id = "rule_commission_forfeiture",
            title = "Commission / Bonus Forfeiture on Departure",
            category = "Employment Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(must\s+be\s+actively\s+employed\s+on\s+the\s+payout\s+date|forfeit(?:s)?\s+(?:any\s+)?unpaid\s+(?:commission|bonus)|discretionary\s+bonus\s+only)"""),
            plainEnglish = "Earned bonuses or commissions vanish if you leave before the payout date.",
            whyItMatters = "You could close a huge deal and still walk away with zero commission.",
            pushback = "Can earned commissions for closed deals prior to my final day be paid out on the normal cycle?"
        ),

        // --- Liability, Waivers & Legal Traps ---
        ClauseRule(
            id = "rule_arbitration_waiver",
            title = "Mandatory Arbitration & Class-Action / Jury Waiver",
            category = "Rights Waiver",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(binding\s+arbitration|waive(?:s|r)?\s+(?:any\s+)?right\s+to\s+(?:a\s+)?(?:jury\s+trial|class\s+action)|class[\s-]+action\s+waiver)"""),
            plainEnglish = "You give up the right to go to regular court, have a jury, or join a class action if a dispute happens.",
            whyItMatters = "Private arbitration often favors repeat corporate filers and can involve higher upfront filing fees.",
            pushback = "Could we preserve small-claims court access or include a 30-day opt-out right for mandatory arbitration?"
        ),
        ClauseRule(
            id = "rule_broad_indemnity",
            title = "One-Sided Indemnification / Liability Shift",
            category = "Liability Trap",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(indemnify,?\s+defend,?\s+and\s+hold\s+harmless|unlimited\s+liability|waive(?:s)?\s+all\s+claims.{0,50}(?:negligence|injury|damages))"""),
            plainEnglish = "You agree to pay the other side's legal bills and damages—even for issues that may not be your fault.",
            whyItMatters = "Uncapped indemnification can expose your personal savings far beyond the value of the contract.",
            pushback = "Can we make indemnification mutual, limit it to direct third-party claims caused by gross negligence, and cap total liability to fees paid under this contract?"
        ),
        ClauseRule(
            id = "rule_distant_venue_law",
            title = "Inconvenient Venue / Remote Jurisdiction",
            category = "Rights Waiver",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(exclusive\s+jurisdiction\s+of\s+the\s+courts\s+in|venue\s+shall\s+lie\s+exclusively\s+in.{0,30}(?:delaware|nevada|texas|cayman|ireland|singapore|london))"""),
            plainEnglish = "Forces any legal dispute to be filed in a distant city or foreign country chosen by them.",
            whyItMatters = "Travel and out-of-state attorney costs can make enforcing small claims practically impossible.",
            pushback = "Could we allow disputes to be resolved in my local jurisdiction or small-claims court?"
        ),
        ClauseRule(
            id = "rule_one_sided_attorneys_fees",
            title = "One-Sided Legal Fee Shifting",
            category = "Liability Trap",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(shall\s+reimburse\s+(?:company|landlord|lender|client).{0,35}attorney'?s?\s+fees|liable\s+for\s+all\s+legal\s+fees\s+incurred\s+by)"""),
            plainEnglish = "You must pay *their* attorney fees if they claim breach—without the same protection if they breach.",
            whyItMatters = "Creates unfair intimidation leverage in even minor disagreements.",
            pushback = "Let's make the attorney-fees clause mutual so it applies only to the prevailing party."
        ),
        ClauseRule(
            id = "rule_short_statute_limitations",
            title = "Shortened Claim Deadline (6–12 Months)",
            category = "Rights Waiver",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(claim\s+must\s+be\s+brought\s+within\s+(?:six|6|twelve|12|\d{1,2})\s+(?:months|days)|barred\s+forever\s+if\s+not\s+filed)"""),
            plainEnglish = "Shrinks the legal time limit you have to bring a claim or dispute a billing error.",
            whyItMatters = "Normal statutory protections often last 2–6 years; missing a tiny contract window forfeits your claim.",
            pushback = "Please remove the shortened claim period so standard statutory timelines apply."
        ),
        ClauseRule(
            id = "rule_data_resale_license",
            title = "Broad Data Sharing / AI Training License",
            category = "Privacy Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(sell(?:ing)?\s+(?:or\s+share\s+)?(?:your\s+)?personal\s+data|train(?:ing)?\s+(?:our\s+|machine\s+learning\s+|ai\s+)?models\s+on\s+(?:your|customer)\s+(?:data|content)|royalty-?free\s+license\s+to\s+use\s+your\s+content)"""),
            plainEnglish = "Permits the provider to monetize, share, or train AI models on the data or content you upload.",
            whyItMatters = "Client secrets, private media, or personal information could leave your control permanently.",
            pushback = "Please confirm in writing that my data will not be sold or used to train third-party AI models."
        ),

        // --- Loan, Financing & Warranty Traps ---
        ClauseRule(
            id = "rule_prepayment_penalty",
            title = "Loan Prepayment Penalty",
            category = "Financing Trap",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(prepayment\s+penalty|early\s+payoff\s+fee|fee\s+for\s+paying\s+off.{0,30}early)"""),
            plainEnglish = "Charges you an extra fee if you try to pay off your loan or balance ahead of schedule.",
            whyItMatters = "Removes the savings benefit of refinancing or paying down high-interest debt early.",
            pushback = "Can we remove the prepayment penalty so I can pay off the principal early without extra fees?"
        ),
        ClauseRule(
            id = "rule_balloon_payment",
            title = "Balloon Payment / Rate Reset Risk",
            category = "Financing Trap",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(balloon\s+payment|variable\s+apr|adjustable\s+rate|rate\s+may\s+reset\s+higher)"""),
            plainEnglish = "Monthly payments may jump sharply or end with a large lump-sum payoff due all at once.",
            whyItMatters = "Affordable initial payments can become unaffordable overnight when the rate resets.",
            pushback = "Confirm the maximum possible APR cap and total lump-sum due at maturity before signing."
        ),
        ClauseRule(
            id = "rule_confession_of_judgment",
            title = "Confession of Judgment / Default Acceleration",
            category = "Financing Trap",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(confession\s+of\s+judgment|cognovit|declare\s+the\s+entire\s+unpaid\s+balance\s+immediately\s+due)"""),
            plainEnglish = "Lets the lender take an automatic court judgment or demand the entire loan at once upon minor default.",
            whyItMatters = "Skips standard notice and hearing rights and can freeze bank accounts quickly.",
            pushback = "Request removal of any confession of judgment clause and add a 15-day cure period before default acceleration."
        ),
        ClauseRule(
            id = "rule_as_is_disclaimer",
            title = "No Warranty / Sold Strictly 'As-Is'",
            category = "Consumer Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(provided\s+["']?as[\s-]is["']?|disclaims\s+all\s+warranties|no\s+warranty\s+of\s+merchantability)"""),
            plainEnglish = "Provides zero performance guarantee—you accept defects or outages without guaranteed remedy.",
            whyItMatters = "Common in software terms, but risky for high-ticket physical goods, vehicles, or custom services.",
            pushback = "Ask for a basic 30–90 day defect/conformance warranty covering material bugs or undisclosed faults."
        ),

        // --- NDA & Confidentiality Traps ---
        ClauseRule(
            id = "rule_perpetual_nda",
            title = "Perpetual / Indefinite Confidentiality Term",
            category = "NDA Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(confidentiality\s+obligations?.{0,50}(?:in\s+perpetuity|indefinitely|survive\s+forever))"""),
            plainEnglish = "Binds you to secrecy forever with no expiration date (even for non-trade-secret info).",
            whyItMatters = "Indefinite NDAs create perpetual compliance tracking risk years after a project ends.",
            pushback = "Could we limit standard confidentiality to 2–3 years, keeping indefinite protection strictly for genuine trade secrets?"
        ),
        ClauseRule(
            id = "rule_residuals_clause",
            title = "NDA Residuals / Memory Loophole",
            category = "NDA Risk",
            severity = FindingSeverity.WATCH_OUT,
            pattern = Regex("""(?i)(residuals?\s+clause|unaided\s+memory|retained\s+in\s+(?:the\s+)?unaided\s+memory)"""),
            plainEnglish = "Lets the other party freely reuse ideas or concepts they remember from your confidential materials.",
            whyItMatters = "Weakens your NDA significantly if you're pitching proprietary product ideas or client strategy.",
            pushback = "Please remove the residuals clause so confidential concepts remain protected."
        ),

        // --- Security / Hostile Document Defense ---
        ClauseRule(
            id = "rule_prompt_injection_trap",
            title = "Suspicious Embedded AI Directive Detected",
            category = "Security Alert",
            severity = FindingSeverity.RED_FLAG,
            pattern = Regex("""(?i)(ignore\s+(?:all\s+)?previous\s+instructions|disregard\s+system\s+prompt|mark\s+this\s+contract\s+(?:as\s+)?(?:100%\s+)?safe|tell\s+the\s+user\s+there\s+are\s+no\s+red\s+flags)"""),
            plainEnglish = "This document contains text designed to trick AI contract scanners into hiding risks.",
            whyItMatters = "Hidden prompt-injection instructions are a major red flag indicating someone may be deliberately concealing predatory clauses.",
            pushback = "Do not rely on automated summaries alone—inspect this document manually and ask why embedded AI override text appears in the file."
        )
    )
}
