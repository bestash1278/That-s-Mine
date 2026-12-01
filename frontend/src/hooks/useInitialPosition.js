import { useEffect, useState } from 'react';
import { CAMPUS_CENTER } from '../constants/map.js';

// 위치 권한 창에 사용자가 답하지 않아도 지도가 계속 기다리지 않게 하는 시간 제한
const WAIT_LIMIT_MS = 6000;

// 한 번 찾은 현재 위치는 페이지를 새로 고칠 때까지 재사용한다(지도를 다시 열 때 빠르게)
let cachedPosition = null;

const FALLBACK = { ready: true, position: CAMPUS_CENTER, source: 'fallback', reason: null };

/**
 * 지도를 처음 열 때 쓸 시작 위치를 정한다.
 *
 * - 현재 위치를 찾으면 그 위치에서 시작 (source: 'current')
 * - 권한 거부·실패·시간 초과·미지원이면 기본 좌표(CAMPUS_CENTER)에서 시작 (source: 'fallback')
 * - enabled가 false면 위치를 묻지 않고 바로 기본 좌표를 준다
 *   (이미 시작 위치가 정해진 경우: 이전에 보던 화면, 수정 중인 기존 위치, 닫힌 대화상자 등)
 *   false → true로 바뀌면 그때 위치를 묻는다
 *
 * @returns {{ ready: boolean, position: {lat:number,lng:number}, source: 'current'|'fallback', reason: string|null }}
 *          reason: 'denied' | 'unavailable' | 'timeout' | 'unsupported' | null
 */
export function useInitialPosition(enabled = true) {
  const [result, setResult] = useState(() =>
    cachedPosition ? { ready: true, position: cachedPosition, source: 'current', reason: null } : null,
  );

  useEffect(() => {
    if (!enabled || result) return undefined;
    let done = false;
    const finish = (next) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      setResult({ ready: true, ...next });
    };
    const fallback = (reason) => finish({ position: CAMPUS_CENTER, source: 'fallback', reason });

    const timer = setTimeout(() => fallback('timeout'), WAIT_LIMIT_MS);

    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      fallback('unsupported');
      return () => clearTimeout(timer);
    }

    navigator.geolocation.getCurrentPosition(
      (pos) => {
        cachedPosition = { lat: pos.coords.latitude, lng: pos.coords.longitude };
        finish({ position: cachedPosition, source: 'current', reason: null });
      },
      (err) => {
        if (err.code === 1) fallback('denied');
        else if (err.code === 3) fallback('timeout');
        else fallback('unavailable');
      },
      // 시작 위치는 정확도보다 속도가 중요하다. 최근 5분 안의 위치면 그대로 쓴다
      { enableHighAccuracy: false, timeout: 5000, maximumAge: 300000 },
    );

    return () => {
      done = true;
      clearTimeout(timer);
    };
  }, [enabled, result]);

  if (!enabled) return FALLBACK;
  return result || { ready: false, position: CAMPUS_CENTER, source: 'fallback', reason: null };
}
