package com.example.domain.glossary

data class LegalJargonEntry(
    val id: String,
    val term: String,
    val category: String,
    val aliases: List<String>,
    val plainEnglish: String,
    val watchOutTip: String,
    val fairCounterExample: String
)

object LegalJargonGlossary {

    val entries: List<LegalJargonEntry> = listOf(
        LegalJargonEntry(
            id = "indemnify",
            term = "Indemnify & Hold Harmless",
            category = "Liability",
            aliases = listOf("indemnify", "indemnification", "hold harmless"),
            plainEnglish = "A promise to pay for someone else's lawsuits, legal bills, or losses if something goes wrong.",
            watchOutTip = "One-sided indemnification with unlimited liability can force you to pay far more than you earned on the contract.",
            fairCounterExample = "Make indemnification mutual and cap total liability at fees paid under the agreement."
        ),
        LegalJargonEntry(
            id = "binding_arbitration",
            term = "Binding Arbitration",
            category = "Disputes",
            aliases = listOf("binding arbitration", "arbitration", "arbitrator"),
            plainEnglish = "You give up your right to go to public court or have a jury trial, and must use a private referee instead.",
            watchOutTip = "Arbitration filing fees and out-of-state rules often favor big companies and make small disputes expensive.",
            fairCounterExample = "Keep an explicit carve-out for local small claims court for disputes under $10,000."
        ),
        LegalJargonEntry(
            id = "class_action_waiver",
            term = "Class-Action Waiver",
            category = "Disputes",
            aliases = listOf("class action", "class-action", "representative action"),
            plainEnglish = "Prevents you from joining together with other customers or tenants in a single group lawsuit.",
            watchOutTip = "Companies use this so small overcharges are too costly for any one person to fight alone.",
            fairCounterExample = "Ask to preserve small-claims rights or strike the waiver in consumer/employment agreements."
        ),
        LegalJargonEntry(
            id = "evergreen_renewal",
            term = "Evergreen / Auto-Renewal",
            category = "Renewals",
            aliases = listOf("automatically renew", "auto-renew", "evergreen", "successive"),
            plainEnglish = "The contract locks in for another full term automatically unless you cancel within a strict advance window.",
            watchOutTip = "Missing a 60-day certified-mail deadline by even one day can trap you for another 12 months.",
            fairCounterExample = "Convert automatically to month-to-month after the initial term with email cancellation."
        ),
        LegalJargonEntry(
            id = "work_made_for_hire",
            term = "Work Made for Hire",
            category = "IP & Rights",
            aliases = listOf("work made for hire", "work for hire", "all right, title"),
            plainEnglish = "The client automatically owns the copyright to everything you create from the moment you make it.",
            watchOutTip = "Broad clauses sometimes sweep in your reusable tools, libraries, portfolio rights, or side projects.",
            fairCounterExample = "Transfer final deliverables only upon full payment, and carve out your pre-existing tools."
        ),
        LegalJargonEntry(
            id = "perpetual_irrevocable",
            term = "Perpetual & Irrevocable",
            category = "IP & Rights",
            aliases = listOf("perpetual", "irrevocable", "in perpetuity", "worldwide"),
            plainEnglish = "Rights granted forever, worldwide, that you can never take back—even if the other side breaches later.",
            watchOutTip = "Never grant perpetual rights to your likeness, code, or reusable assets without fair compensation.",
            fairCounterExample = "Limit licenses to the agreed project scope and conditioned on full payment."
        ),
        LegalJargonEntry(
            id = "non_compete",
            term = "Non-Compete Covenant",
            category = "Restrictions",
            aliases = listOf("non-compete", "not directly or indirectly engage", "compete"),
            plainEnglish = "Blocks you from working for competitors or taking similar freelance clients for months or years after leaving.",
            watchOutTip = "Overbroad 12-to-24-month bans can cut off your primary source of income.",
            fairCounterExample = "Replace non-compete language with a narrow confidentiality (NDA) clause."
        ),
        LegalJargonEntry(
            id = "non_solicitation",
            term = "Non-Solicitation",
            category = "Restrictions",
            aliases = listOf("non-solicitation", "solicit", "poach"),
            plainEnglish = "Stops you from recruiting the other party's staff or pitching their existing clients for a set period.",
            watchOutTip = "Watch out for wording that bans serving customers who reach out to you independently.",
            fairCounterExample = "Limit non-solicitation to active recruitment of team members you directly worked with, for 6 months."
        ),
        LegalJargonEntry(
            id = "liquidated_damages",
            term = "Liquidated Damages",
            category = "Money & Fees",
            aliases = listOf("liquidated damages", "early termination fee", "exit penalty", "early exit"),
            plainEnglish = "A pre-set penalty fee you must pay if you break or end the contract early, regardless of actual loss.",
            watchOutTip = "Flat penalties like 50%–100% of remaining rent or fees can be far higher than actual damages.",
            fairCounterExample = "Cap early exit fees at 1 month's rent/retainer or actual re-leasing costs."
        ),
        LegalJargonEntry(
            id = "limitation_of_liability",
            term = "Limitation of Liability",
            category = "Liability",
            aliases = listOf("limitation of liability", "unlimited liability", "aggregate liability", "liable"),
            plainEnglish = "Puts a dollar ceiling on how much one party can be forced to pay if something goes wrong.",
            watchOutTip = "Check whether the cap protects only the company while leaving your liability completely uncapped.",
            fairCounterExample = "Make liability caps mutual and equal to fees paid over the prior 12 months."
        ),
        LegalJargonEntry(
            id = "consequential_damages",
            term = "Consequential Damages",
            category = "Liability",
            aliases = listOf("consequential", "indirect damages", "lost profits", "special damages"),
            plainEnglish = "Secondary chain-reaction losses—like lost business revenue or missed opportunities—beyond the direct bill.",
            watchOutTip = "Being on the hook for a big client's lost profits can turn a small mistake into bankruptcy-level debt.",
            fairCounterExample = "Both parties mutually waive indirect, special, and consequential damages."
        ),
        LegalJargonEntry(
            id = "force_majeure",
            term = "Force Majeure",
            category = "Renewals",
            aliases = listOf("force majeure", "act of god", "beyond reasonable control"),
            plainEnglish = "Excuses delays or cancellation without penalty when extraordinary disasters (floods, strikes, outages) strike.",
            watchOutTip = "Some contracts let the company suspend service for force majeure while still billing you monthly.",
            fairCounterExample = "Allow penalty-free cancellation if a force majeure outage lasts longer than 15–30 days."
        ),
        LegalJargonEntry(
            id = "severability",
            term = "Severability",
            category = "General",
            aliases = listOf("severability", "unenforceable", "invalid"),
            plainEnglish = "If a judge strikes down one illegal sentence, the rest of the contract stays alive and binding.",
            watchOutTip = "Companies sometimes include aggressive terms assuming severability will simply trim them down if challenged.",
            fairCounterExample = "Don't rely on a court striking bad clauses later—negotiate them out before signing."
        ),
        LegalJargonEntry(
            id = "joint_and_several",
            term = "Joint & Several Liability",
            category = "Liability",
            aliases = listOf("joint and several", "jointly and severally"),
            plainEnglish = "Every co-signer (like roommates) can personally be forced to pay 100% of the total bill—not just their share.",
            watchOutTip = "If one roommate moves out or stops paying, the landlord can pursue you alone for the entire lease.",
            fairCounterExample = "Ask for individual leases or an early roommate-replacement process in writing."
        ),
        LegalJargonEntry(
            id = "unilateral_modification",
            term = "Unilateral Modification",
            category = "Renewals",
            aliases = listOf("sole discretion", "at any time", "increase fees", "modify these terms"),
            plainEnglish = "Lets one party change the price, rules, or terms whenever they want without needing your new signature.",
            watchOutTip = "Allows sudden price hikes or sneaky rule changes mid-contract.",
            fairCounterExample = "Require 30 days' advance notice and give you a penalty-free right to cancel if terms change."
        ),
        LegalJargonEntry(
            id = "termination_for_convenience",
            term = "Termination for Convenience",
            category = "Renewals",
            aliases = listOf("without cause", "for convenience", "at its discretion", "terminate this agreement at any time"),
            plainEnglish = "Allows a party to cancel the contract for any reason (or no reason at all) without proving you did anything wrong.",
            watchOutTip = "If only the client can walk away without cause, you could lose booked income overnight.",
            fairCounterExample = "Add a 14-to-30-day notice period and require payment for all work done plus a kill fee."
        ),
        LegalJargonEntry(
            id = "as_is",
            term = "As-Is / No Warranty",
            category = "Liability",
            aliases = listOf("as-is", "as is", "no warranty", "implied warranty"),
            plainEnglish = "You accept the apartment, item, or software in its current state—flaws included—with little repair guarantee.",
            watchOutTip = "In leases, combining 'as-is' with repair duties shifts expensive plumbing or HVAC bills onto the tenant.",
            fairCounterExample = "Document all existing defects in a move-in checklist and keep structural repairs on the landlord."
        ),
        LegalJargonEntry(
            id = "waiver_of_subrogation",
            term = "Waiver of Negligence / Subrogation",
            category = "Liability",
            aliases = listOf("waives all claims", "negligence", "subrogation", "waiver"),
            plainEnglish = "Gives up your (or your insurer's) right to hold the other party accountable even if their carelessness causes harm.",
            watchOutTip = "Broad liability waivers attempt to shield businesses from their own faulty equipment or unsafe spaces.",
            fairCounterExample = "Carve out gross negligence, willful misconduct, and mandatory safety obligations."
        ),
        LegalJargonEntry(
            id = "pay_when_paid",
            term = "Pay-When-Paid / Net 90",
            category = "Money & Fees",
            aliases = listOf("receipt of funds", "net 90", "net 60", "end customer"),
            plainEnglish = "Your payment waits 60–90 days—or worse, until the agency's own client pays them first.",
            watchOutTip = "If the end client disappears, you risk never getting paid for completed work.",
            fairCounterExample = "Require Net 15 or Net 30 payment independent of third-party customer payments."
        ),
        LegalJargonEntry(
            id = "wear_and_tear",
            term = "Normal Wear & Tear",
            category = "Money & Fees",
            aliases = listOf("wear and tear", "security deposit", "forfeited"),
            plainEnglish = "Everyday aging of a rental (minor paint fade, light carpet traffic) that landlords normally cannot deduct from deposits.",
            watchOutTip = "Leases that deduct 'normal wear and tear' turn your security deposit into a hidden extra fee.",
            fairCounterExample = "State explicitly that normal wear and tear is excluded from security deposit deductions."
        ),
        LegalJargonEntry(
            id = "assignment",
            term = "Assignment & Subletting",
            category = "General",
            aliases = listOf("assignment", "assign", "sublet", "sublease"),
            plainEnglish = "Whether a party can hand over its rights and duties under the contract to someone else.",
            watchOutTip = "Contracts often let the company sell your contract freely while banning you from subletting if you must move.",
            fairCounterExample = "Require consent not to be unreasonably withheld for qualified subtenants or replacements."
        ),
        LegalJargonEntry(
            id = "attorneys_fees",
            term = "One-Way Attorney's Fees",
            category = "Disputes",
            aliases = listOf("attorney", "legal fees", "collection costs"),
            plainEnglish = "Says you must pay the other side's lawyer bills if they take legal action, often even if they win minor claims.",
            watchOutTip = "One-way fee clauses raise your downside risk while letting the other side sue risk-free.",
            fairCounterExample = "Require a mutual 'prevailing party' clause so whoever wins recovers reasonable fees."
        ),
        LegalJargonEntry(
            id = "governing_law_venue",
            term = "Governing Law & Venue",
            category = "Disputes",
            aliases = listOf("governing law", "jurisdiction", "venue", "state of"),
            plainEnglish = "Picks which state or country's laws apply—and which city you must travel to if there is a lawsuit.",
            watchOutTip = "A far-away venue clause makes defending yourself prohibitively expensive.",
            fairCounterExample = "Set venue to the county where you live or perform the services."
        ),
        LegalJargonEntry(
            id = "sole_satisfaction",
            term = "Sole Satisfaction Acceptance",
            category = "Money & Fees",
            aliases = listOf("sole satisfaction", "sole discretion", "unlimited revisions"),
            plainEnglish = "Payment or acceptance depends purely on the client's subjective mood rather than objective specs.",
            watchOutTip = "Paired with unlimited revisions, a client can withhold payment indefinitely while requesting extra work.",
            fairCounterExample = "Tie approval to written scope specs, 2 revision rounds, and auto-acceptance after 5 business days."
        )
    )

    val categories: List<String> by lazy {
        listOf("All") + entries.map { it.category }.distinct()
    }

    fun findById(id: String): LegalJargonEntry? = entries.find { it.id == id }

    fun findMatchingTerms(vararg texts: String): List<LegalJargonEntry> {
        val combined = texts.joinToString("\n").lowercase()
        if (combined.isBlank()) return emptyList()
        return entries.filter { entry ->
            entry.aliases.any { alias ->
                val pattern = Regex("""(?<![a-z0-9])${Regex.escape(alias.lowercase())}(?![a-z0-9])""")
                pattern.containsMatchIn(combined)
            }
        }
    }

    fun search(query: String, category: String? = null): List<LegalJargonEntry> {
        val q = query.trim().lowercase()
        return entries.filter { entry ->
            val matchesCat = category.isNullOrBlank() || category == "All" || entry.category == category
            val matchesQuery = q.isEmpty() ||
                entry.term.lowercase().contains(q) ||
                entry.plainEnglish.lowercase().contains(q) ||
                entry.watchOutTip.lowercase().contains(q) ||
                entry.aliases.any { it.contains(q) }
            matchesCat && matchesQuery
        }
    }
}
