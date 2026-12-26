package com.example.domain.scan

import com.example.data.local.DemoContractSamples
import com.example.domain.model.ContractType
import com.example.domain.model.UserRole

data class StarterContractTemplate(
    val id: String,
    val chipLabel: String,
    val title: String,
    val contractType: ContractType,
    val userRole: UserRole,
    val sampleText: String
)

object StarterContractTemplates {

    val all: List<StarterContractTemplate> = listOf(
        StarterContractTemplate(
            id = "lease",
            chipLabel = "Apartment Lease",
            title = "Oakwood Residential Lease",
            contractType = ContractType.LEASE,
            userRole = UserRole.TENANT,
            sampleText = DemoContractSamples.RESIDENTIAL_LEASE
        ),
        StarterContractTemplate(
            id = "freelance",
            chipLabel = "Freelance SOW",
            title = "NovaCorp Freelance Agreement",
            contractType = ContractType.FREELANCE,
            userRole = UserRole.FREELANCER,
            sampleText = DemoContractSamples.FREELANCE_AGREEMENT
        ),
        StarterContractTemplate(
            id = "gym",
            chipLabel = "Gym Membership",
            title = "Apex Fitness 24-Month Agreement",
            contractType = ContractType.GYM,
            userRole = UserRole.MEMBER_BUYER,
            sampleText = DemoContractSamples.GYM_MEMBERSHIP
        ),
        StarterContractTemplate(
            id = "employment",
            chipLabel = "Job Offer",
            title = "Acme Tech Senior Offer Letter",
            contractType = ContractType.EMPLOYMENT,
            userRole = UserRole.EMPLOYEE,
            sampleText = """
ACME TECHNOLOGIES INC. — OFFER OF EMPLOYMENT
Candidate: Samira Patel | Email: samira.patel@example.com

1. COMPENSATION & SIGN-ON BONUS: Base salary is $135,000.00/year plus a $12,000.00 sign-on bonus. If Employee resigns or is terminated for any reason within 24 months of start date, Employee must repay 100% of the sign-on bonus within 15 days.

2. INVENTIONS & SIDE PROJECTS: All inventions, designs, or code conceived or created by Employee during employment, whether on or off working hours or using personal equipment, shall be the sole and exclusive property of Company as a work made for hire.

3. NON-COMPETE & DISPUTES: For 18 months following termination, Employee shall not work for or advise any competing technology company anywhere in North America. All disputes shall be resolved exclusively by mandatory binding arbitration with a class-action waiver.
            """.trimIndent()
        ),
        StarterContractTemplate(
            id = "nda",
            chipLabel = "One-Way NDA",
            title = "Vertex Mutual / Unilateral NDA",
            contractType = ContractType.NDA,
            userRole = UserRole.FREELANCER,
            sampleText = """
VERTEX LABS LLC — CONFIDENTIALITY & NON-DISCLOSURE AGREEMENT
Recipient: Morgan Kim | Email: morgan@studio.example.com

1. UNILATERAL OBLIGATIONS: Recipient agrees to hold all disclosed business, technical, and oral information in strict perpetual confidence. Discloser owes no confidentiality obligation regarding Recipient's proposals or pricing.

2. NO EXCLUSIONS & REMEDIES: Confidentiality obligations apply indefinitely without exception for prior knowledge or independent development. Recipient agrees to indemnify and hold harmless Discloser with unlimited liability for any alleged breach, and Discloser may obtain injunctive relief without posting bond.

3. HIDDEN RESTRICTIONS: For 12 months after discussions end, Recipient shall not solicit or work with any customer or partner introduced by Discloser.
            """.trimIndent()
        )
    )
}
