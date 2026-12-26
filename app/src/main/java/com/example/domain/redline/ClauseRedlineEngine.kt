package com.example.domain.redline

import com.example.domain.model.ClauseFinding
import com.example.domain.model.ContractType
import com.example.domain.model.FindingSeverity
import com.example.domain.model.UserRole

data class ClauseRedlineSuggestion(
    val title: String,
    val originalExcerpt: String,
    val fairRewrite: String,
    val rationale: String,
    val category: String
)

data class PlaybookTemplate(
    val id: String,
    val contractType: ContractType,
    val title: String,
    val summary: String,
    val mustHaveProtections: List<String>,
    val walkAwayTraps: List<String>,
    val sampleClauses: List<Pair<String, String>>
)

/**
 * Offline redline clause rewriter & negotiation playbook library.
 * Generates balanced, plain-English replacement clauses ready to copy into email or docs.
 */
object ClauseRedlineEngine {

    fun generateRedline(
        finding: ClauseFinding,
        userRole: UserRole
    ): ClauseRedlineSuggestion {
        val signature = "${finding.title} ${finding.category} ${finding.exactQuote}".lowercase()
        val original = finding.exactQuote.trim().ifBlank {
            if (finding.severity == FindingSeverity.MISSING_CLAUSE) {
                "(Not present in current draft — recommended addition)"
            } else {
                finding.plainEnglishExplanation
            }
        }

        val (fairRewrite, rationale) = if (finding.severity == FindingSeverity.MISSING_CLAUSE) {
            generateMissingSafeguardClause(finding, userRole)
        } else {
            when {
                "auto" in signature && "renew" in signature -> {
                    "At the end of the initial term, this Agreement shall convert to a month-to-month arrangement at the same rate. Either party may cancel at any time with 30 days' notice sent by email to the address on file. Any renewal term requires advance affirmative consent in writing." to
                        "Eliminates silent multi-month lock-ins and lets you cancel by email instead of certified mail."
                }
                "early" in signature && ("termination" in signature || "exit" in signature || "buyout" in signature || "penalty" in signature) -> {
                    "Either party may terminate this Agreement upon 30 days' written notice (including email). If terminated early without cause, any remaining payment obligation shall be limited to documented, non-cancelable costs actually incurred, not to exceed one (1) month's standard fee." to
                        "Replaces steep punitive buyouts with a predictable, proportional notice period."
                }
                "indemn" in signature || "unlimited liability" in signature || ("hold harmless" in signature) -> {
                    "Each party's total cumulative liability under this Agreement shall not exceed the total fees paid or payable in the twelve (12) months preceding the claim, excluding gross negligence or willful misconduct. Neither party shall be liable for indirect, consequential, or lost-profit damages." to
                        "Caps catastrophic personal exposure and makes liability mutual instead of one-sided."
                }
                "intellectual property" in signature || "work made for hire" in signature || "pre-existing" in signature -> {
                    "Upon full and final payment, Client shall own the final deliverables created specifically for this project. Contractor retains sole ownership of all pre-existing tools, code libraries, templates, and general know-how, granting Client a non-exclusive license to use them solely as embedded in the final deliverables." to
                        "Protects your reusable toolkit and ensures IP transfers only after you get paid."
                }
                "non-compete" in signature || "noncompete" in signature || "restrict" in signature && "compet" in signature -> {
                    "During the term and for 6 months thereafter, neither party shall directly solicit the other party's key employees assigned to this project. Nothing in this Agreement restricts ${userRole.displayName} from performing general services or working in the same industry for unrelated clients or employers." to
                        "Replaces an overly broad career freeze with a fair, narrow non-solicitation clause."
                }
                "net 60" in signature || "net 90" in signature || "receipt of funds" in signature || "pay-when-paid" in signature -> {
                    "Undisputed invoices are due and payable within fifteen (15) days of invoice date (Net 15), regardless of when Client receives payment from any third party. Past-due balances accrue a modest late fee of 1.5% per month after a 5-day grace period." to
                        "Removes cash-flow delays and decouples your pay from the client's end-customer risk."
                }
                "unlimited revision" in signature || "sole satisfaction" in signature || "scope" in signature -> {
                    "The fixed fee includes up to two (2) consolidated rounds of reasonable revisions within the agreed project scope. Additional requests or changes outside scope shall be documented in a written Change Order and billed at the agreed hourly rate before work begins." to
                        "Stops unpaid scope creep by putting a clear ceiling on revision rounds."
                }
                "late fee" in signature || "enhancement fee" in signature || "non-refundable" in signature -> {
                    "Fees are locked for the duration of the initial term. A one-time late fee applies only after a 5-business-day grace period and shall not exceed 3% of the overdue amount (or the maximum permitted by law, whichever is lower). No unscheduled annual or administrative surcharges may be added mid-term." to
                        "Adds a reasonable grace period and prevents surprise mid-term fee hikes."
                }
                "deposit" in signature || "wear and tear" in signature || "cleaning" in signature -> {
                    "Landlord shall return the full security deposit within 21 days after move-out, minus only itemized, receipt-backed costs for damage beyond normal wear and tear. Normal aging, light scuffing, and routine turnover cleaning shall not be deducted from the deposit." to
                        "Guarantees itemized accounting and protects your deposit from routine wear deductions."
                }
                "repair" in signature || "as-is" in signature || "hvac" in signature || "plumbing" in signature -> {
                    "Landlord shall maintain the premises in safe, habitable condition and cover all structural, plumbing, electrical, HVAC, and included-appliance repairs not caused by Tenant's negligence or misuse. Tenant shall notify Landlord promptly when repairs are needed." to
                        "Returns major building and appliance maintenance back to the property owner."
                }
                "enter" in signature && ("notice" in signature || "access" in signature || "inspection" in signature) -> {
                    "Except in a genuine emergency threatening safety or property, Landlord shall provide at least 24 hours' advance written or email notice before entering the premises, and non-emergency visits shall occur only during reasonable daytime hours (9:00 AM – 6:00 PM)." to
                        "Establishes legally standard privacy and advance notice before entry."
                }
                "arbitration" in signature || "class-action" in signature || "waiver" in signature -> {
                    "The parties will first try in good faith to resolve any dispute within 15 days. If unresolved, either party may pursue claims in small claims court or a court of competent jurisdiction in the local venue where the services were performed or premises are located. Nothing waives rights that cannot legally be waived." to
                        "Preserves access to local small claims court and avoids expensive mandatory arbitration."
                }
                "unilateral" in signature || "sole discretion" in signature || "increase fees" in signature -> {
                    "Material changes to pricing or terms require at least 30 days' advance written notice and take effect only upon the start of the next billing cycle. If the other party objects in writing, they may terminate without penalty prior to the effective date and receive a prorated refund of prepaid fees." to
                        "Gives you notice and a penalty-free exit if the terms change unfairly."
                }
                else -> {
                    val basePushback = finding.suggestedPushback.trim()
                    val body = if (basePushback.isNotBlank()) {
                        "Suggested revision: $basePushback Both parties agree these terms shall apply mutually and reasonably, with at least 30 days' email notice prior to any material change."
                    } else {
                        "Both parties agree that this obligation shall be mutual, commercially reasonable, and limited to direct damages capped at fees paid under this Agreement."
                    }
                    body to "Softens one-sided language into a balanced, plain-English clause."
                }
            }
        }

        return ClauseRedlineSuggestion(
            title = finding.title,
            originalExcerpt = original,
            fairRewrite = fairRewrite,
            rationale = rationale,
            category = finding.category
        )
    }

    private fun generateMissingSafeguardClause(
        finding: ClauseFinding,
        userRole: UserRole
    ): Pair<String, String> {
        val key = "${finding.id} ${finding.title}".lowercase()
        return when {
            "deposit_return" in key || ("deposit" in key && "return" in key) ->
                "Security Deposit Return: Landlord shall return Tenant's full security deposit within twenty-one (21) days after move-out and key surrender, less only itemized, receipt-backed costs for physical damage beyond ordinary wear and tear." to
                    "Locks in a statutory-style deposit return deadline and itemized receipt protection."
            "entry_notice" in key || ("entry" in key && "notice" in key) ->
                "Notice of Entry: Except in an immediate emergency threatening safety or property, Landlord shall provide at least twenty-four (24) hours' advance written or email notice before entering the premises, scheduled between 9:00 AM and 6:00 PM." to
                    "Protects quiet enjoyment and prevents surprise unannounced visits."
            "late_fee" in key || "late-payment" in key ->
                "Invoice Payment & Late-Payment Protection: Undisputed invoices not paid within 15 days of receipt accrue interest at 1.5% per month after a 5-day written cure notice. ${userRole.displayName} may pause services without penalty if any undisputed invoice remains over 15 days past due." to
                    "Creates real financial incentive to pay on time and gives you a safe pause right."
            "kill_fee" in key || "completed work" in key ->
                "Early Cancellation / Kill Fee: If Client pauses or cancels the project without fault of Contractor, Client shall pay within 10 business days for all completed milestones, approved expenses, and logged hours worked to date (minimum 25% of remaining project fee)." to
                    "Ensures your blocked calendar time and completed work are paid if the client walks away."
            "gym_hardship" in key || "medical" in key || "relocat" in key ->
                "Medical & Relocation Freeze/Exit: Member may freeze billing for up to 3 months or cancel without early termination penalty upon providing a medical note or proof of relocation more than 25 miles from any club location." to
                    "Prevents paying membership dues when life or health makes attendance impossible."
            "severance" in key ->
                "Notice & Severance Protection: If Employee is terminated without Cause or due to position elimination, Company shall provide at least thirty (30) days' written notice (or pay in lieu thereof) plus pro-rated earned bonus and accrued PTO." to
                    "Establishes a fair financial cushion during layoffs or restructuring."
            "prior_ip" in key || "side-project" in key || "inventions" in key ->
                "Exhibit A — Prior Inventions & Off-Hours Exclusion: Employee retains sole ownership of all pre-existing repositories, apps, and inventions listed on Exhibit A, as well as any future work developed entirely on Employee's own time without Company equipment or confidential information." to
                    "Cleanly separates your existing side projects and off-hours work before day one."
            "nda_carveouts" in key || "carve-out" in key ->
                "Standard Confidentiality Exclusions: Confidential Information does not include information that (a) becomes publicly available through no breach, (b) was lawfully known prior to disclosure, (c) is received from a third party without restriction, or (d) is independently developed without use of Disclosing Party's materials." to
                    "Protects you from liability over public industry knowledge or independent work."
            "loan_grace" in key || "grace period" in key ->
                "Payment Grace Period: Borrower shall have a ten (10) calendar day grace period following each scheduled payment due date before any late fee applies, interest escalates, or default/credit reporting is triggered." to
                    "Prevents minor bank-holiday or weekend clearing delays from triggering punitive penalties."
            else ->
                "Protective Safeguard — ${finding.title}: The parties agree to include explicit written ${finding.category.lowercase()} terms prior to execution: ${finding.suggestedPushback.ifBlank { "obligations shall be mutual, time-bounded, and cancellable via email notice." }}" to
                    "Turns an unwritten expectation into enforceable contract protection before signing."
        }
    }

    val playbooks: List<PlaybookTemplate> = listOf(
        PlaybookTemplate(
            id = "pb_lease",
            contractType = ContractType.LEASE,
            title = "Residential Lease Playbook",
            summary = "Key protections for renters before paying a security deposit or signing a 12-month lease.",
            mustHaveProtections = listOf(
                "24-hour advance written notice before landlord entry (non-emergency)",
                "Landlord responsibility for HVAC, plumbing, electrical, and major appliances",
                "Itemized security deposit return within statutory window (excluding normal wear)",
                "Month-to-month conversion option instead of automatic 12-month renewal"
            ),
            walkAwayTraps = listOf(
                "Non-refundable cleaning/move-in fees deducted on top of full deposit",
                "Tenant pays for structural or major mechanical repairs over $50–$100",
                "Silent entry 'at any time without notice' or automatic deposit forfeiture"
            ),
            sampleClauses = listOf(
                "Fair Deposit Return" to "Landlord shall return the security deposit within 21 days of move-out, less only itemized, receipt-backed repairs for damage beyond normal wear and tear.",
                "Quiet Enjoyment & Notice" to "Except in emergencies, Landlord shall give at least 24 hours' written or email notice prior to entering the premises during normal daytime hours."
            )
        ),
        PlaybookTemplate(
            id = "pb_freelance",
            contractType = ContractType.FREELANCE,
            title = "Freelance / SOW Playbook",
            summary = "Protect your cash flow, reusable code/templates, and weekends on client projects.",
            mustHaveProtections = listOf(
                "Defined milestone schedule with Net 15 payment (no pay-when-paid)",
                "Hard cap of 2 consolidated revision rounds plus paid Change Orders",
                "Pre-existing IP/tools remain yours; client owns final deliverables upon payment",
                "Mutual liability cap equal to fees paid over the past 12 months"
            ),
            walkAwayTraps = listOf(
                "Unlimited revisions until client's 'sole satisfaction'",
                "Assignment of all pre-existing tools, templates, or open-source libraries",
                "Broad 12–24 month non-compete blocking work in your own specialty"
            ),
            sampleClauses = listOf(
                "IP Upon Full Payment" to "Upon receipt of full payment, Client owns the final custom deliverables. Contractor retains all pre-existing tools and grants Client a non-exclusive license to use them within the deliverables.",
                "Scope & Revisions" to "Fixed pricing includes two (2) consolidated revision rounds within agreed scope. Additional changes require a written Change Order billed separately."
            )
        ),
        PlaybookTemplate(
            id = "pb_employment",
            contractType = ContractType.EMPLOYMENT,
            title = "Job Offer & Employment Playbook",
            summary = "Check equity, bonus clawbacks, side-project IP ownership, and post-exit restrictions.",
            mustHaveProtections = listOf(
                "Clear carve-out for personal side projects built off-hours on personal devices",
                "Pro-rated bonus/commission language if terminated without cause",
                "Written severance or reasonable notice terms for non-probationary roles"
            ),
            walkAwayTraps = listOf(
                "Company claims ownership of 'all inventions conceived during employment' without carve-out",
                "Sign-on or relocation clawback lasting 24+ months even if laid off",
                "Broad post-employment non-compete barring similar roles nationwide"
            ),
            sampleClauses = listOf(
                "Side-Project IP Carve-Out" to "Inventions developed entirely on Employee's own time without using Company equipment, facilities, or confidential information remain Employee's sole property.",
                "Fair Clawback Exception" to "Repayment obligations for sign-on or relocation assistance do not apply if employment ends due to layoff, position elimination, or termination without cause."
            )
        ),
        PlaybookTemplate(
            id = "pb_gym",
            contractType = ContractType.GYM,
            title = "Gym & Membership Playbook",
            summary = "Stop surprise annual enhancement fees, certified-mail cancellations, and lock-ins.",
            mustHaveProtections = listOf(
                "Cancel anytime via email or online portal (no certified mail required)",
                "30-day advance notice before any rate increase with penalty-free cancellation",
                "Medical or relocation freeze/exit without penalty"
            ),
            walkAwayTraps = listOf(
                "Auto-renewal into another 12-month commitment with 60-day notice window",
                "Early termination fee equal to 50%–100% of remaining dues",
                "Complete waiver of liability even for gross negligence or broken equipment"
            ),
            sampleClauses = listOf(
                "One-Click / Email Cancellation" to "Member may cancel or pause this membership by sending an email or using the member portal at least 15 days before the next billing cycle, with written confirmation provided within 3 business days.",
                "Fee Lock Guarantee" to "Monthly dues shall remain fixed during the initial term. No unscheduled annual enhancement or facility fees may be billed without 30 days' notice and a right to cancel penalty-free."
            )
        ),
        PlaybookTemplate(
            id = "pb_nda",
            contractType = ContractType.NDA,
            title = "NDA & Confidentiality Playbook",
            summary = "Make sure secrecy rules are mutual, time-limited, and don't trap public ideas.",
            mustHaveProtections = listOf(
                "Mutual obligations protecting both sides equally",
                "Standard exclusions (public info, independently developed, already known)",
                "Clear expiration term of 2–3 years (not perpetual for general business info)"
            ),
            walkAwayTraps = listOf(
                "One-way NDA that binds only you",
                "Perpetual confidentiality covering unmarked verbal discussions",
                "Hidden non-solicitation, IP assignment, or exclusivity buried inside an NDA"
            ),
            sampleClauses = listOf(
                "Standard Confidentiality Exclusions" to "Confidential Information excludes information that is publicly available, already lawfully possessed, received from a third party without restriction, or independently developed without reference to the disclosing party's materials.",
                "Reasonable NDA Term" to "Confidentiality obligations expire three (3) years after the effective date of this Agreement, except for validly designated trade secrets which remain protected while legally qualifying as such."
            )
        )
    )

    fun playbookFor(type: ContractType): PlaybookTemplate {
        return playbooks.firstOrNull { it.contractType == type } ?: playbooks.first()
    }
}
