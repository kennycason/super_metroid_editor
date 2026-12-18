package com.supermetroid.editor.rom

/** Semantic role of a relocatable ROM segment. The kind is planning/reporting
 * metadata; every segment is still subject to the same allocation checks. */
enum class RomSegmentKind {
    ROOM_DATA,
    SOURCE_ASSET,
    GENERATED_PATCH,
    MANAGED_CODE,
    HOOK_HELPER,
    MUSIC,
    GRAPHICS,
    TEXT,
    CUSTOM_ASM,
    OTHER,
}

/** Durable placement intent. [id] identifies the logical segment and never
 * contains its compiled address. A build resolves the intent to a placement. */
data class RomSegmentRequest(
    val id: String,
    val owner: String,
    val kind: RomSegmentKind,
    val label: String,
    val size: Int,
    val alignment: Int = 1,
    val allowedBanks: List<Int>,
    /** Human-readable pointer/runtime restriction, retained by the planner. */
    val constraint: String? = null,
    /** Identity of the authored resource. Never infer a source location from the display label. */
    val sourceMacro: String? = null,
) {
    fun validate(): RomSegmentRequest = apply {
        require(id.isNotBlank() && id.length <= 240 && id.none { it == '\n' || it == '\r' }) {
            "ROM segment ID must be a non-blank single-line value"
        }
        require(owner.isNotBlank() && label.isNotBlank()) { "$id has a blank owner or label" }
        require(size > 0) { "$id allocation size must be positive" }
        require(alignment > 0) { "$id alignment must be positive" }
        require(allowedBanks.isNotEmpty() && allowedBanks.distinct().size == allowedBanks.size &&
            allowedBanks.all { it in 0x80..0xFF }) { "$id has invalid or duplicate LoROM banks" }
        require(constraint == null || constraint.isNotBlank()) { "$id has a blank constraint description" }
    }
}

data class RomSegmentPlacement(
    val request: RomSegmentRequest,
    val allocation: RomAllocation,
) {
    init {
        request.validate()
        require(allocation.request == request) { "${request.id} placement lost its allocation request" }
        require(allocation.size == request.size && allocation.bank in request.allowedBanks &&
            allocation.canonicalPcOffset % request.alignment == 0) { "${request.id} placement violates its request" }
    }
}

/** Capacities exclude alignment padding and respect the same protected ranges as reserve(). */
data class RomSegmentBankCapacity(
    val bank: Int,
    val totalBytes: Int,
    val largestBytes: Int,
    val largestSnesStart: Int?,
    val reservations: List<RomAllocation>,
) {
    val largestSnesEndInclusive: Int? get() = largestSnesStart?.let { it + largestBytes - 1 }
}

data class RomSegmentFailure(
    val request: RomSegmentRequest,
    val banks: List<RomSegmentBankCapacity>,
) {
    val totalCompatibleBytes = banks.sumOf { it.totalBytes }
    val largestBlock = banks.maxByOrNull { it.largestBytes }?.takeIf { it.largestBytes > 0 }
    val largestCompatibleBytes = largestBlock?.largestBytes ?: 0
    val largestCompatibleBank = largestBlock?.bank
    val blockingOwners = banks.flatMap { it.reservations }.mapNotNull { it.request?.owner }.distinct().sorted()
    val exceedsBank: Boolean get() = request.size > 0x8000
    val fragmented: Boolean get() = !exceedsBank && totalCompatibleBytes >= request.size && largestCompatibleBytes < request.size
    val safeNextActions: List<String> get() = buildList {
        if (exceedsBank) {
            add("Reduce this segment to fit one 32 KiB LoROM bank. Adding banks cannot increase that limit")
        } else if (fragmented) {
            add("Use the ROM Space Planner to identify allocations you can move or remove to free a contiguous block")
        } else {
            add("Reduce this segment or release another allocation in one of its allowed banks")
        }
        if (!exceedsBank && request.allowedBanks.any { id -> id >= 0xE0 && banks.none { it.bank == id } }) {
            add("Check whether the project's 4 MiB capacity can provide an allowed expansion bank")
        }
        add("Preserve the declared pointer and bank constraints when moving a segment")
    }

    fun message(): String = buildString {
        fun hex(value: Int) = "\$" + value.toString(16).uppercase()
        append(request.label).append(" needs ").append(request.size).append(" contiguous bytes")
        append(" aligned to ").append(request.alignment)
        append(" in ").append(request.allowedBanks.joinToString { hex(it) })
        append(". Segment ").append(request.id).append(" · owner ").append(request.owner)
        if (largestBlock != null) {
            append(". The largest compatible block is ").append(largestCompatibleBytes)
                .append(" bytes in bank ").append(hex(largestBlock.bank))
                .append(" (").append(hex(requireNotNull(largestBlock.largestSnesStart)))
                .append("–").append(hex(requireNotNull(largestBlock.largestSnesEndInclusive))).append(")")
        } else {
            append(". No verified compatible free range is available")
        }
        append(". ").append(totalCompatibleBytes).append(" total compatible bytes")
        if (fragmented) append(". Compatible space is fragmented")
        if (blockingOwners.isNotEmpty()) append(". Reservations in these banks belong to ")
            .append(blockingOwners.joinToString(limit = 8))
        request.constraint?.let { append(". Constraint · ").append(it) }
        append(". Safe next steps · ").append(safeNextActions.joinToString(". "))
    }
}

class RomSegmentAllocationException(val failure: RomSegmentFailure) :
    IllegalStateException(failure.message())

/** Typed facade over one [RomFreeSpaceAllocator] session. All scopes and
 * observers share the same cursors and reservations. */
class RomSegmentAllocationRegistry(private val allocator: RomFreeSpaceAllocator) {
    fun reserve(request: RomSegmentRequest): RomSegmentPlacement {
        val checked = request.validate()
        val allocation = allocator.reserve(checked) ?: throw RomSegmentAllocationException(failure(checked))
        return RomSegmentPlacement(checked, allocation)
    }

    fun allocate(request: RomSegmentRequest, bytes: ByteArray): RomSegmentPlacement {
        require(bytes.size == request.size) {
            "${request.id} declares ${request.size} bytes but received ${bytes.size}"
        }
        val placement = reserve(request)
        allocator.write(placement.allocation, bytes)
        return placement
    }

    /** Registers a placement already emitted by a checked compile so later
     * exporters share its ownership and cannot allocate over it. */
    fun adopt(placement: RomSegmentPlacement, pcOffsetDelta: Int = 0) {
        require(pcOffsetDelta >= 0) { "Adopted ROM placement offset cannot be negative" }
        allocator.adopt(
            if (pcOffsetDelta == 0) placement.allocation
            else placement.allocation.copy(pcOffset = placement.allocation.pcOffset + pcOffsetDelta),
        )
    }

    fun scopedAllocator(
        owner: String,
        kind: RomSegmentKind,
        idPrefix: String = owner,
        constraint: String? = null,
    ): RomFreeSpaceAllocator = allocator.scoped(owner, kind, idPrefix, constraint)

    fun snapshot(banks: Iterable<Int>): RomFreeSpaceSnapshot = allocator.snapshot(banks)

    fun baselineSnapshot(banks: Iterable<Int>): RomFreeSpaceSnapshot = allocator.baselineSnapshot(banks)

    fun failure(request: RomSegmentRequest): RomSegmentFailure {
        request.validate()
        val snapshot = allocator.snapshot(request.allowedBanks)
        val reservations = snapshot.allocations.groupBy { it.bank }
        val banks = snapshot.banks.map { bank ->
            fun capacity(range: RomFreeSpaceRange) =
                allocator.alignedCapacity(range.pcStart, range.pcEndExclusive, request.alignment)
            val largest = bank.ranges.maxByOrNull(::capacity)?.takeIf { capacity(it) > 0 }
            RomSegmentBankCapacity(
                bank = bank.bank,
                totalBytes = bank.ranges.sumOf(::capacity),
                largestBytes = largest?.let(::capacity) ?: 0,
                largestSnesStart = largest?.let { allocator.alignedSnesStart(it.pcStart, request.alignment) },
                reservations = reservations[bank.bank].orEmpty(),
            )
        }
        return RomSegmentFailure(request, banks)
    }

}
