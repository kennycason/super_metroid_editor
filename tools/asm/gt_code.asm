; GT Code rewards. The vanilla Golden Torizo init still checks ABXY.
lorom

org $AAC91E
    jmp.w ApplyGtCode

macro set_amount(value, current, maximum)
    lda.l <value>
    bmi ?keep                   ; $FFFF keeps both words
    sta.w <current>
    sta.w <maximum>
?keep:
endmacro

macro edit_upgrades(address, keep, grant)
    lda.w <address>
    and.l <keep>
    ora.l <grant>
    sta.w <address>
endmacro

org $AAFA00
ApplyGtCode:
    %set_amount(Energy, $09C2, $09C4)
    %set_amount(ReserveEnergy, $09D6, $09D4)
    %set_amount(Missiles, $09C6, $09C8)
    %set_amount(SuperMissiles, $09CA, $09CC)
    %set_amount(PowerBombs, $09CE, $09D0)
    %edit_upgrades($09A2, KeepEquipment, GrantEquipment)
    %edit_upgrades($09A4, KeepEquipment, GrantEquipment)
    %edit_upgrades($09A6, KeepBeams, GrantBeams)
    %edit_upgrades($09A8, KeepBeams, GrantBeams)
    rtl
warnpc $AAFA80

; Layout shared with GtCodePatch. Defaults match the vanilla GT Code.
org $AAFA80
Energy:         dw 700
ReserveEnergy:  dw 300
Missiles:       dw 100
SuperMissiles:  dw 20
PowerBombs:     dw 20
KeepEquipment:  dw $0000
GrantEquipment: dw $F337
KeepBeams:      dw $0000
GrantBeams:     dw $100F
