export interface ShuffleCycleResult {
  nextIndex: number;
  playedIds: string[];
}

export const getNextShuffleCycleTrack = (
  trackIds: string[],
  currentIndex: number,
  playedIds: string[],
  random: () => number = Math.random
): ShuffleCycleResult => {
  if (trackIds.length === 0) return { nextIndex: -1, playedIds: [] };

  const played = new Set(playedIds);
  let candidates = trackIds
    .map((id, index) => ({ id, index }))
    .filter(({ id }) => !played.has(id));

  if (candidates.length === 0) {
    candidates = trackIds
      .map((id, index) => ({ id, index }))
      .filter(({ index }) => trackIds.length === 1 || index !== currentIndex);
    if (candidates.length === 0) candidates = [{ id: trackIds[0], index: 0 }];
    const choice = candidates[Math.floor(random() * candidates.length)];
    const currentId = trackIds[currentIndex];
    return { nextIndex: choice.index, playedIds: currentId === choice.id ? [choice.id] : [currentId, choice.id] };
  }

  const choice = candidates[Math.floor(random() * candidates.length)];
  return { nextIndex: choice.index, playedIds: [...played, choice.id] };
};
