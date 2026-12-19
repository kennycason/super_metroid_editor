; Stoke can replace a pending turn with a spit on the same frame, then resume
; walking off its ledge. Only roll for a spit after a supported step.
lorom

; The wall path has just called TurnStokeAround. The ledge path already returns
; carry clear from the failed floor probe (the turn routine preserves carry).
org $A28A82
    clc
    rts

; Both movement routines leave X pointing at the current enemy. Use the space
; occupied by the redundant LDX EnemyIndex to test the movement result.
org $A28AA7
DecideWhetherToAttack:
    bcc .return
    nop
org $A28AC7
.return:                       ; native RTS, returning carry clear
