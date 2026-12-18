import type { PatchId, PatchOption, ServicePatchMetadata } from './types';

// Lite sends a ROM with both ROM and IPS requests. Preserve a saved selection
// that the current service cannot apply until the user explicitly clears it.
export function resolvePatchOptions(
  options: PatchOption[],
  enabled: Record<PatchId, boolean>,
  patches?: ServicePatchMetadata[],
) {
  const supported = new Set(patches?.filter((patch) => patch.headlessSupported).map((patch) => patch.id));
  const available = options.filter((option) => !patches || supported.has(option.id));
  const unsupported = options.filter((option) => enabled[option.id] && !available.includes(option));
  const visible = options.filter((option) => available.includes(option) || enabled[option.id]);
  return { available, visible, unsupported };
}
