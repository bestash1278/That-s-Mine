import { useState, useEffect } from 'react';
import { useParams, useLocation, useNavigate, Link } from 'react-router-dom';
import { MapPin, Archive, AlertCircle, Phone, Clock, FileText, ArrowLeft, Pencil, Trash2, UserCheck } from 'lucide-react';
import { formatDate } from '../utils/dateUtils.js';
import Button from '../components/common/Button.jsx';
import Card from '../components/common/Card.jsx';
import LocationCard from '../components/common/LocationCard.jsx';
import ItemLocationMap from '../components/map/ItemLocationMap.jsx';
import StatusBadge from '../components/common/StatusBadge.jsx';
import LoadingState from '../components/common/LoadingState.jsx';
import ErrorState from '../components/common/ErrorState.jsx';
import ConfirmDialog from '../components/common/ConfirmDialog.jsx';
import LockNotice from '../components/mypage/LockNotice.jsx';
import client, { toUserError } from '../api/client.js';
import { deleteFoundItem } from '../api/foundItems.js';
import { getMyFoundItem } from '../api/me.js';
import { FoundItemStatus } from '../constants/status.js';
import { useAuth } from '../contexts/AuthContext.jsx';
import { getReturnEligibility } from '../api/returnRequests.js';

export default function ItemDetailPage() {
  const { id } = useParams();
  const location = useLocation();
  const navigate = useNavigate();

  const [item, setItem] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const { isAuthenticated, isAdmin } = useAuth();
  // 로그인했을 때만: 지금 반환 신청을 할 수 있는지(못 하면 이유)와 내 신청 상태
  const [eligibility, setEligibility] = useState(null);
  // 로그인했을 때만: 내가 신고한 물품이면 { editable, lockReason }, 아니면 null
  const [mine, setMine] = useState(null);
  const [deleteOpen, setDeleteOpen] = useState(false);
  const [deleteState, setDeleteState] = useState({ busy: false, error: null });
  // 수정 후 돌아왔을 때 안내 (한 번만 보여 준다)
  const [notice, setNotice] = useState(location.state?.notice || null);
  // 추가 사진이 있으면 작은 사진을 눌러 크게 본다
  const [photoIndex, setPhotoIndex] = useState(0);

  useEffect(() => {
    const fetchItem = async () => {
      setLoading(true);
      setError(null);
      try {
        const response = await client.get(`/found-items/${id}`);
        setItem(response.data?.data);
      } catch (err) {
        setError('물품 정보를 불러올 수 없습니다.');
        console.error(err);
      } finally {
        setLoading(false);
      }
    };

    fetchItem();
  }, [id]);

  useEffect(() => {
    let cancelled = false;
    setEligibility(null);
    if (!isAuthenticated) return undefined;
    getReturnEligibility(id)
      .then((data) => {
        if (!cancelled) setEligibility(data);
      })
      .catch(() => {
        // 안내를 못 불러와도 신청 화면에서 서버가 다시 확인하므로 버튼은 그대로 둔다
      });
    return () => {
      cancelled = true;
    };
  }, [id, isAuthenticated]);

  // 내 물품인지 확인: 본인 물품 조회 API가 성공하면 내 것이다(남의 물품이면 403/404)
  useEffect(() => {
    let cancelled = false;
    setMine(null);
    if (!isAuthenticated) return undefined;
    getMyFoundItem(id)
      .then((data) => {
        if (!cancelled) setMine({ editable: Boolean(data?.editable), lockReason: data?.lockReason || null });
      })
      .catch(() => {
        // 남의 물품이거나 확인 실패: 일반 화면(반환 신청)으로 둔다
      });
    return () => {
      cancelled = true;
    };
  }, [id, isAuthenticated]);

  const handleDelete = async () => {
    setDeleteState({ busy: true, error: null });
    try {
      await deleteFoundItem(id);
      navigate('/mypage?tab=found', { replace: true, state: { notice: `'${item?.title || '습득물'}' 신고를 삭제했어요.` } });
    } catch (err) {
      setDeleteState({ busy: false, error: toUserError(err, '삭제하지 못했습니다.').message });
    }
  };

  const handleBack = () => {
    const { state } = location;
    navigate(state?.from || '/items');
  };

  const handleReturn = () => {
    navigate(`/return-request/${id}`, { state: { from: location.state?.from } });
  };

  if (loading) {
    return <LoadingState />;
  }

  if (error || !item) {
    return <ErrorState message={error} onRetry={() => window.location.reload()} />;
  }

  const {
    title,
    description,
    categoryName,
    foundDate,
    foundTime,
    foundLocation,
    foundLocationDetail,
    foundBuildingName,
    status,
    statusLabel,
    imageUrls = [],
    createdAt,
    storageInfo,
    custodyType,
  } = item;

  const isSameBuilding = foundBuildingName && storageInfo?.buildingName === foundBuildingName;
  const isReturned = status === FoundItemStatus.RETURNED;
  const isTemporary = custodyType === 'TEMPORARY';
  const isLeftAtLocation = custodyType === 'LEFT_AT_LOCATION';

  return (
    <div className="space-y-6 pb-52 lg:pb-6">
      {/* 상단 정보 */}
      <div className="space-y-4">
        {/* 사진: 대표 사진 + 추가 사진 */}
        {imageUrls && imageUrls.length > 0 && (
          <div className="space-y-2">
            {/* 사진 전체가 보이도록 잘라내지 않고(object-contain) 남는 곳은 배경으로 채운다. 누르면 원본을 새 탭에서 연다 */}
            <a
              href={imageUrls[Math.min(photoIndex, imageUrls.length - 1)]}
              target="_blank"
              rel="noreferrer"
              className="flex h-72 w-full items-center justify-center overflow-hidden rounded-lg bg-gray-100 md:h-[28rem]"
              aria-label="사진 원본 크게 보기(새 탭)"
            >
              <img
                src={imageUrls[Math.min(photoIndex, imageUrls.length - 1)]}
                alt={`${title} 사진 ${Math.min(photoIndex, imageUrls.length - 1) + 1}/${imageUrls.length}`}
                className="h-full w-full object-contain"
              />
            </a>
            {imageUrls.length > 1 && (
              <ul className="flex gap-2" aria-label="추가 사진">
                {imageUrls.map((url, index) => (
                  <li key={url}>
                    <button
                      type="button"
                      onClick={() => setPhotoIndex(index)}
                      aria-label={`사진 ${index + 1} 보기`}
                      aria-pressed={index === photoIndex}
                      className={`block h-16 w-16 overflow-hidden rounded border-2 ${index === photoIndex ? 'border-primary' : 'border-transparent'}`}
                    >
                      <img src={url} alt="" className="h-full w-full object-cover" />
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}

        {/* 물품명, 상태, 카테고리 */}
        <Card className="space-y-3">
          <div className="space-y-2">
            <h1 className="text-2xl font-bold text-text">{title}</h1>
            <p className="text-sm text-sub">{categoryName}</p>
            {createdAt && <p className="text-sm text-sub">등록 {formatDate(createdAt)}</p>}
          </div>

          <div className="flex items-center gap-3">
            <StatusBadge status={status} label={statusLabel} />
          </div>
        </Card>

        {/* 공개 특징 */}
        {description && (
          <Card>
            <p className="text-text whitespace-pre-line">{description}</p>
          </Card>
        )}
      </div>

      {/* 발견한 곳 */}
      <LocationCard icon={MapPin} color="text-error" title="발견한 곳">
        <div className="space-y-2">
          <div>
            <p className="text-xs text-sub">발견 날짜</p>
            <p className="font-medium">{foundDate}</p>
          </div>

          {foundTime && (
            <div>
              <p className="text-xs text-sub">발견 시간</p>
              <p className="font-medium">{String(foundTime).slice(0, 5)}</p>
            </div>
          )}

          {foundBuildingName && (
            <div>
              <p className="text-xs text-sub">건물</p>
              <p className="font-medium">{foundBuildingName}</p>
            </div>
          )}

          {foundLocationDetail && (
            <div>
              <p className="text-xs text-sub">상세 위치</p>
              <p className="font-medium">{foundLocationDetail}</p>
            </div>
          )}

          <p className="text-xs text-sub">{foundLocation}</p>
        </div>
      </LocationCard>

      {/* 지금 보관 중인 곳 */}
      <LocationCard icon={Archive} color="text-primary" title="지금 보관 중인 곳">
        <div className="space-y-3">
          {isTemporary ? (
            <div className="space-y-2">
              <p className="text-sm font-medium">습득자가 임시 보관 중</p>
              <p className="text-xs text-sub">
                습득자의 연락처는 공개되지 않아요. 반환 신청을 하면 관리 부서가 연결해 드려요.
              </p>
            </div>
          ) : isLeftAtLocation ? (
            <div className="space-y-2">
              <p className="text-sm font-medium">발견한 곳에 그대로 있어요</p>
              <p className="text-xs text-sub">
                습득자가 물건을 옮기지 않았어요. 위의 발견 위치로 가서 직접 확인해 주세요. 이미 다른 사람이 가져갔을 수도 있어요.
              </p>
            </div>
          ) : !storageInfo ? (
            item.storageLocation && custodyType === 'HANDED_OVER' ? (
              <div className="space-y-1">
                <p className="text-xs text-sub">보관 장소</p>
                <p className="font-medium">{item.storageLocation}</p>
                {item.storageLocationDetail && <p className="text-sm">{item.storageLocationDetail}</p>}
              </div>
            ) : (
              <p className="text-sub font-medium">보관 장소 확인 중</p>
            )
          ) : (
            <div className="space-y-2">
              {storageInfo.buildingName && (
                <div>
                  <p className="text-xs text-sub">건물</p>
                  <p className="font-medium">{storageInfo.buildingName}</p>
                </div>
              )}

              {storageInfo.storageName && (
                <div>
                  <p className="text-xs text-sub">보관 장소</p>
                  <p className="font-medium">{storageInfo.storageName}</p>
                </div>
              )}

              {storageInfo.detailLocation && (
                <div>
                  <p className="text-xs text-sub">상세 위치</p>
                  <p className="font-medium">{storageInfo.detailLocation}</p>
                </div>
              )}

              {isSameBuilding && (
                <div className="bg-blue-50 p-2 rounded text-xs text-primary font-medium">
                  발견한 곳과 같은 건물에 보관 중
                </div>
              )}
            </div>
          )}
        </div>
      </LocationCard>

      {/* 발견·보관 위치 지도 (지도를 쓸 수 없으면 표시하지 않음, 위 글로 같은 정보를 볼 수 있음) */}
      <ItemLocationMap item={item} />

      {/* 찾아가는 방법 */}
      {!isTemporary && storageInfo && (
        <LocationCard icon={FileText} color="text-primary" title="찾아가는 방법">
          <div className="space-y-3">
            {storageInfo.operatingHours && (
              <div className="flex gap-3">
                <Clock size={16} className="text-primary flex-shrink-0 mt-0.5" />
                <div>
                  <p className="text-xs text-sub">운영 시간</p>
                  <p className="text-sm font-medium">{storageInfo.operatingHours}</p>
                </div>
              </div>
            )}

            {storageInfo.contactPhone && (
              <div className="flex gap-3">
                <Phone size={16} className="text-primary flex-shrink-0 mt-0.5" />
                <div>
                  <p className="text-xs text-sub">문의처</p>
                  <p className="text-sm font-medium">{storageInfo.contactPhone}</p>
                </div>
              </div>
            )}

            {storageInfo.pickupGuide && (
              <div>
                <p className="text-xs text-sub">수령 절차</p>
                <p className="text-sm font-medium whitespace-pre-line">
                  {storageInfo.pickupGuide}
                </p>
              </div>
            )}

            <div className="bg-yellow-50 p-3 rounded flex gap-2">
              <AlertCircle size={16} className="text-yellow-700 flex-shrink-0 mt-0.5" />
              <p className="text-xs text-yellow-900">
                실제 수령 시 담당자가 소유 여부를 확인합니다.
              </p>
            </div>
          </div>
        </LocationCard>
      )}

      {notice && (
        <p role="status" className="flex items-center justify-between gap-2 rounded bg-green-50 p-3 text-sm text-green-900">
          {notice}
          <button type="button" onClick={() => setNotice(null)} className="min-h-[32px] px-1 font-medium underline">
            닫기
          </button>
        </p>
      )}

      {/* 하단 액션 버튼 */}
      <div className="fixed lg:relative bottom-16 left-0 right-0 z-30 lg:bottom-auto bg-white border-t lg:border-t-0 p-4 space-y-3 shadow-lg lg:shadow-none">
        {isAdmin ? (
          <div className="space-y-2 rounded bg-gray-50 p-3 text-center text-sm text-text">
            <p>관리자 계정은 반환 신청을 할 수 없어요. 이 물품의 상태·보관 위치는 관리자 화면에서 관리해요.</p>
            <Link to="/admin" className="inline-flex min-h-[44px] items-center font-medium text-primary underline">
              관리자 화면으로
            </Link>
          </div>
        ) : mine ? (
          <div className="space-y-2">
            <p className="flex items-center gap-2 text-sm font-medium text-primary">
              <UserCheck size={18} aria-hidden="true" /> 내가 신고한 물품이에요
            </p>
            {!mine.editable && <LockNotice id="item-lock-reason" reason={mine.lockReason} />}
            <div className="flex gap-2">
              {mine.editable ? (
                <Link
                  to={`/mypage/found-items/${id}/edit`}
                  state={{ returnTo: `/items/${id}`, returnState: location.state?.from ? { from: location.state.from } : {} }}
                  className="inline-flex min-h-[44px] flex-1 items-center justify-center gap-1 rounded border-2 border-primary px-4 font-medium text-primary hover:bg-blue-50"
                >
                  <Pencil size={16} aria-hidden="true" /> 수정
                </Link>
              ) : (
                <Button variant="outline" disabled className="flex-1" aria-describedby="item-lock-reason">
                  <Pencil size={16} className="mr-1" aria-hidden="true" /> 수정
                </Button>
              )}
              <Button
                variant="outline"
                disabled={!mine.editable}
                aria-describedby={mine.editable ? undefined : 'item-lock-reason'}
                onClick={() => {
                  setDeleteState({ busy: false, error: null });
                  setDeleteOpen(true);
                }}
                className="flex-1 !border-error !text-error hover:!bg-red-50"
              >
                <Trash2 size={16} className="mr-1" aria-hidden="true" /> 삭제
              </Button>
            </div>
          </div>
        ) : isReturned ? (
          <div className="bg-gray-50 p-3 rounded text-center text-sm text-sub">
            이미 반환된 물품입니다.
          </div>
        ) : eligibility && !eligibility.canRequest ? (
          <div className="space-y-2 rounded bg-gray-50 p-3 text-center text-sm text-text">
            <p>{eligibility.blockReason}</p>
            {eligibility.myRequest && (
              <Link to="/mypage?tab=returns" className="inline-flex min-h-[44px] items-center font-medium text-primary underline">
                내 반환 신청 보기
              </Link>
            )}
          </div>
        ) : (
          <Button onClick={handleReturn} variant="primary" className="w-full">
            반환 신청
          </Button>
        )}

        <Button onClick={handleBack} variant="outline" className="w-full">
          <ArrowLeft size={18} className="mr-2" /> 목록으로
        </Button>
      </div>

      <ConfirmDialog
        isOpen={deleteOpen}
        title="습득물 신고를 삭제할까요?"
        message={`'${title}' 신고가 분실물 조회와 지도에서 사라집니다. 삭제한 신고는 되돌릴 수 없어요.`}
        confirmLabel="삭제"
        danger
        busy={deleteState.busy}
        error={deleteState.error}
        onConfirm={handleDelete}
        onCancel={() => !deleteState.busy && setDeleteOpen(false)}
      />
    </div>
  );
}
