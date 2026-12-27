package com.example.data.local

/** Test-only contract text used by exporters and redaction tests. */
object TestContractSamples {
    val RESIDENTIAL_LEASE = """
        RESIDENTIAL LEASE AGREEMENT
        Tenant: Taylor Chen | Phone: 415-555-0194 | Address: 785 Oakwood Drive, Unit 302

        1. RENT & DEPOSITS: Monthly rent is $2,350.00 due on the 1st of each month, with a
        $2,350.00 security deposit and a mandatory cleaning fee of $450.00 (non-refundable).
        Late rent incurs a 10% late fee after 3 days.

        2. RENEWAL: Lease term ends August 31, 2027 and will automatically renew for an
        additional year unless Tenant provides 60 days written notice before expiration.
        Early vacating requires paying an early termination fee of $4,700.00.

        3. REPAIRS & ACCESS: Tenant accepts the unit in as-is condition with no warranty.
        Landlord may enter the premises at any time without notice for inspections.

        4. DEPOSIT FORFEITURE: Any minor scuffing results in the security deposit being
        automatically forfeited in full.
    """.trimIndent()
}
