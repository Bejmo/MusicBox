import assert from 'node:assert/strict';
import test from 'node:test';
import { getNextShuffleCycleTrack } from '../src/store/shuffleCycle.ts';

test('selects every track once before starting another shuffle cycle', () => {
  const ids = ['a', 'b', 'c'];
  let current = 0;
  let played = ['a'];
  const picked: string[] = [];
  const chooseFirst = () => 0;

  for (let turn = 0; turn < ids.length - 1; turn += 1) {
    const result = getNextShuffleCycleTrack(ids, current, played, chooseFirst);
    current = result.nextIndex;
    played = result.playedIds;
    picked.push(ids[current]);
  }

  assert.deepEqual(new Set(['a', ...picked]), new Set(ids));
  const nextCycle = getNextShuffleCycleTrack(ids, current, played, chooseFirst);
  assert.notEqual(ids[nextCycle.nextIndex], ids[current]);
  assert.equal(nextCycle.playedIds.length, 2);
});

test('repeats the only track without producing an invalid index', () => {
  assert.deepEqual(getNextShuffleCycleTrack(['solo'], 0, ['solo']), {
    nextIndex: 0,
    playedIds: ['solo'],
  });
});
