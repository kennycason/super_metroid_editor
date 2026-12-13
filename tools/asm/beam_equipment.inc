; Native file save copies $09A2–$0A01 to SRAM. The six low bits disable
; Quick Charge, Overcharge, and the four Long Beam tiers, respectively.
; Older saves with no equipment tag start with every collected upgrade on.
!beamDisabled = $09F8
!beamEquipmentTag = $4540
!beamEquipmentTagMask = $FFC0

macro maskDisabledBeamUpgrades(firstBit)
    pha
    lda.w !beamDisabled
    and.w #!beamEquipmentTagMask
    cmp.w #!beamEquipmentTag
    bne ?done
    lda.w !beamDisabled
    if <firstBit> != 0
        lsr #<firstBit>
    endif
    eor.w #$FFFF
    and.b $01,s
    sta.b $01,s
?done:
    pla
endmacro
