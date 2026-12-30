import { useCallback, useEffect, useRef, useState } from 'react';
import { BrowserQRCodeReader, type IScannerControls } from '@zxing/browser';
import { AlertCircle, Camera, CameraOff, CheckCircle2, ImageUp, QrCode, Users } from 'lucide-react';
import { toast } from 'sonner';
import { Badge } from '@/src/components/atoms/Badge';
import { Button } from '@/src/components/atoms/Button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/src/components/atoms/Dialog';
import { Input } from '@/src/components/atoms/Input';
import { Select } from '@/src/components/atoms/Select';
import {
  EmptyState,
  ErrorState,
  TableSkeleton,
} from '@/src/components/molecules/DataState';
import { Pagination } from '@/src/components/molecules/Pagination';
import { SearchBar } from '@/src/components/molecules/SearchBar';
import { useCheckInTicket, useEventRegistrations } from '@/src/hooks/useEvents';
import {
  RegistrationStatus,
  type BmwEvent,
  type CheckInResponse,
} from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDateTime, formatEnumLabel } from '@/src/utils/formatters';

interface EventParticipantsCheckInDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  event: BmwEvent | null;
}

const TICKET_QR_CODE = /^TKT-[A-Za-z0-9_-]{1,60}$/;

export function EventParticipantsCheckInDialog({
  open,
  onOpenChange,
  event,
}: EventParticipantsCheckInDialogProps) {
  const [statusFilter, setStatusFilter] = useState<RegistrationStatus | 'ALL'>('ALL');
  const [searchUser, setSearchUser] = useState('');
  const [page, setPage] = useState(1);
  const [ticketCode, setTicketCode] = useState('');
  const [lastCheckIn, setLastCheckIn] = useState<CheckInResponse | null>(null);
  const [checkInError, setCheckInError] = useState<string | null>(null);
  const [cameraActive, setCameraActive] = useState(false);
  const [cameraError, setCameraError] = useState<string | null>(null);
  const [decodingImage, setDecodingImage] = useState(false);

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const scannerControlsRef = useRef<IScannerControls | null>(null);
  const cameraSessionRef = useRef(0);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const registrationsQuery = useEventRegistrations(
    open && event ? event.id : null,
    { status: statusFilter, page, pageSize: 8 }
  );
  const checkInMutation = useCheckInTicket();

  const releaseCamera = useCallback(() => {
    cameraSessionRef.current += 1;
    if (scannerControlsRef.current) {
      scannerControlsRef.current.stop();
      scannerControlsRef.current = null;
    }
    if (videoRef.current?.srcObject) {
      const stream = videoRef.current.srcObject as MediaStream;
      stream.getTracks().forEach((track) => track.stop());
      videoRef.current.srcObject = null;
    }
  }, []);

  const stopCamera = useCallback(() => {
    releaseCamera();
    setCameraActive(false);
  }, [releaseCamera]);

  useEffect(() => releaseCamera, [releaseCamera]);

  useEffect(() => {
    if (!open) {
      stopCamera();
      setTicketCode('');
      setLastCheckIn(null);
      setCheckInError(null);
      setCameraError(null);
      setPage(1);
    }
  }, [open, stopCamera]);

  const handleStartCamera = async () => {
    setCameraError(null);
    if (!window.isSecureContext) {
      setCameraError('Camera scanning requires HTTPS or localhost. Upload a QR image or enter the ticket code instead.');
      return;
    }
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError('Camera access is unavailable in this browser. You can upload a QR image or enter the code manually.');
      return;
    }
    const session = ++cameraSessionRef.current;
    const video = videoRef.current;
    if (!video) return;
    setCameraActive(true);
    try {
      const reader = new BrowserQRCodeReader();
      const controls = await reader.decodeFromConstraints(
        { audio: false, video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 } } },
        video,
        (result, _error, activeControls) => {
          if (session !== cameraSessionRef.current) {
            activeControls.stop();
            return;
          }
          const raw = result?.getText()?.trim();
          if (raw && TICKET_QR_CODE.test(raw)) {
            scannerControlsRef.current = activeControls;
            setTicketCode(raw);
            setCheckInError(null);
            setCameraError(null);
            stopCamera();
            toast.success('Ticket detected. Select Validate Check-in to confirm.');
          } else if (raw) {
            setCameraError('This QR code is not a BMW DriveHub ticket.');
          }
        }
      );
      if (session === cameraSessionRef.current) {
        scannerControlsRef.current = controls;
      } else {
        controls.stop();
      }
    } catch (err) {
      if (session !== cameraSessionRef.current) return;
      stopCamera();
      setCameraError(
        err instanceof Error
          ? err.message
          : 'Unable to access camera for QR scanning. Try uploading a QR image or entering the code manually.'
      );
    }
  };

  const handleDecodeQrImage = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    setDecodingImage(true);
    setCameraError(null);
    const objectUrl = URL.createObjectURL(file);
    try {
      let decoded: string | null = null;
      try {
        const reader = new BrowserQRCodeReader();
        const result = await reader.decodeFromImageUrl(objectUrl);
        decoded = result?.getText()?.trim() || null;
      } catch {
        // Fallback to native BarcodeDetector if available
        const BarcodeDetectorCtor = (
          window as unknown as {
            BarcodeDetector?: new (opts: { formats: string[] }) => {
              detect: (source: ImageBitmap) => Promise<Array<{ rawValue?: string }>>;
            };
          }
        ).BarcodeDetector;
        if (BarcodeDetectorCtor) {
          const bitmap = await createImageBitmap(file);
          const detector = new BarcodeDetectorCtor({ formats: ['qr_code'] });
          try {
            const codes = await detector.detect(bitmap);
            decoded = codes.find((c) => TICKET_QR_CODE.test(c.rawValue?.trim() ?? ''))?.rawValue?.trim() || null;
          } finally {
            bitmap.close();
          }
        }
      }

      if (!decoded) {
        toast.error('No valid QR code found in the selected image.');
        return;
      }
      if (!TICKET_QR_CODE.test(decoded)) {
        toast.error('This QR code is not a BMW DriveHub ticket.');
        return;
      }
      setTicketCode(decoded);
      setCheckInError(null);
      toast.success('Ticket detected. Select Validate Check-in to confirm.');
    } catch {
      toast.error('Unable to decode QR code from the selected image.');
    } finally {
      URL.revokeObjectURL(objectUrl);
      setDecodingImage(false);
    }
  };

  const handleCheckIn = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!event) return;
    const trimmed = ticketCode.trim();
    if (!trimmed) {
      toast.error('Please enter or scan a ticket code.');
      return;
    }
    setCheckInError(null);
    try {
      const res = await checkInMutation.mutateAsync({
        eventId: event.id,
        ticketCode: trimmed,
      });
      setLastCheckIn(res);
      toast.success(res.message || 'Check-in confirmed.');
      setTicketCode('');
    } catch (err) {
      const message = extractApiErrorMessage(err);
      setLastCheckIn(null);
      setCheckInError(message);
      toast.error(message);
    }
  };

  const filteredItems = (registrationsQuery.data?.items ?? []).filter((item) => {
    const q = searchUser.trim().toLowerCase();
    return !q || item.userId.toLowerCase().includes(q) || item.id.toLowerCase().includes(q);
  });

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-3xl max-h-[90vh] overflow-y-auto">
        <DialogHeader>
          <DialogTitle>
            Participants & Check-in · {event?.title ?? ''}
          </DialogTitle>
          <DialogDescription>
            Validate attendee tickets via QR scan or manual code and monitor event registrations.
          </DialogDescription>
        </DialogHeader>

        <div className="space-y-6">
          {/* Check-in Section */}
          <div className="space-y-3 rounded-lg border border-border bg-secondary/30 p-4">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-sm font-semibold text-foreground">
                <QrCode className="h-4 w-4 text-[#1C69D4]" aria-hidden="true" />
                <span>Ticket Check-in Validation</span>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <input
                  ref={fileInputRef}
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => void handleDecodeQrImage(e)}
                />
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={decodingImage}
                  onClick={() => fileInputRef.current?.click()}
                >
                  <ImageUp className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{decodingImage ? 'Decoding...' : 'Upload QR Image'}</span>
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={cameraActive ? stopCamera : () => void handleStartCamera()}
                >
                  {cameraActive ? (
                    <>
                      <CameraOff className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Stop Camera</span>
                    </>
                  ) : (
                    <>
                      <Camera className="h-3.5 w-3.5" aria-hidden="true" />
                      <span>Scan QR via Camera</span>
                    </>
                  )}
                </Button>
              </div>
            </div>

            <div hidden={!cameraActive} className="overflow-hidden rounded-md border border-border bg-black">
              <video ref={videoRef} className="max-h-72 w-full object-contain" muted playsInline />
            </div>

            {cameraError ? (
              <div className="rounded-md border border-amber-500/40 bg-amber-500/10 px-3 py-2 text-xs text-amber-300">
                {cameraError}
              </div>
            ) : null}

            <form onSubmit={(e) => void handleCheckIn(e)} className="flex flex-wrap gap-2">
              <Input
                placeholder="Enter or scan ticket code (e.g. TKT-...)"
                value={ticketCode}
                onChange={(e) => setTicketCode(e.target.value)}
                className="flex-1 font-mono"
                aria-label="Ticket code"
              />
              <Button type="submit" disabled={checkInMutation.isPending}>
                {checkInMutation.isPending ? 'Validating...' : 'Validate Check-in'}
              </Button>
            </form>

            {checkInError ? (
              <div className="flex items-center gap-2 rounded-md border border-destructive/40 bg-destructive/10 px-3 py-2 text-xs text-destructive">
                <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
                <span>{checkInError}</span>
              </div>
            ) : null}

            {lastCheckIn ? (
              <div className="flex items-center justify-between gap-3 rounded-md border border-emerald-500/40 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-300">
                <div className="flex items-center gap-2">
                  <CheckCircle2 className="h-4 w-4 shrink-0" aria-hidden="true" />
                  <span>
                    {lastCheckIn.message} · Code:{' '}
                    <span className="font-mono font-semibold">{lastCheckIn.ticket.ticketCode}</span>
                  </span>
                </div>
                {lastCheckIn.ticket.checkInDate ? (
                  <span className="font-mono tabular-nums">
                    {formatDateTime(lastCheckIn.ticket.checkInDate)}
                  </span>
                ) : null}
              </div>
            ) : null}
          </div>

          {/* Participants List */}
          <div className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2 text-sm font-semibold text-foreground">
                <Users className="h-4 w-4 text-[#1C69D4]" aria-hidden="true" />
                <span>
                  Participants ({registrationsQuery.data?.total ?? 0})
                </span>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <div className="w-48">
                  <SearchBar
                    value={searchUser}
                    onChange={setSearchUser}
                    placeholder="Filter by userId..."
                    ariaLabel="Filter participants"
                  />
                </div>
                <div className="w-40">
                  <Select
                    aria-label="Filter registration status"
                    value={statusFilter}
                    onChange={(e) => {
                      setStatusFilter(e.target.value as RegistrationStatus | 'ALL');
                      setPage(1);
                    }}
                  >
                    <option value="ALL">All Statuses</option>
                    <option value={RegistrationStatus.CONFIRMED}>Confirmed</option>
                    <option value={RegistrationStatus.CANCELLED}>Cancelled</option>
                  </Select>
                </div>
              </div>
            </div>

            <div className="rounded-lg border border-border bg-card">
              {registrationsQuery.isLoading ? (
                <TableSkeleton rows={3} />
              ) : registrationsQuery.isError ? (
                <div className="p-4">
                  <ErrorState
                    message={extractApiErrorMessage(registrationsQuery.error)}
                    onRetry={() => void registrationsQuery.refetch()}
                  />
                </div>
              ) : filteredItems.length === 0 ? (
                <EmptyState
                  title="No participants found"
                  description="No registrations match the current status or search filter."
                />
              ) : (
                <div className="space-y-3 p-3">
                  <div className="overflow-x-auto">
                    <table className="w-full border-collapse text-left text-xs">
                      <thead>
                        <tr className="border-b border-border bg-secondary/60 text-muted-foreground">
                          <th className="px-3 py-2">User ID</th>
                          <th className="px-3 py-2">Registered At</th>
                          <th className="px-3 py-2">Status</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-border">
                        {filteredItems.map((reg) => (
                          <tr key={reg.id}>
                            <td className="px-3 py-2 font-mono text-foreground">{reg.userId}</td>
                            <td className="px-3 py-2 font-mono text-muted-foreground tabular-nums">
                              {formatDateTime(reg.registeredAt)}
                            </td>
                            <td className="px-3 py-2">
                              <Badge
                                variant={
                                  reg.status === RegistrationStatus.CONFIRMED
                                    ? 'success'
                                    : 'danger'
                                }
                              >
                                {formatEnumLabel(reg.status)}
                              </Badge>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <Pagination
                    page={registrationsQuery.data?.page ?? 1}
                    totalPages={registrationsQuery.data?.totalPages ?? 1}
                    totalItems={registrationsQuery.data?.total ?? 0}
                    onPageChange={setPage}
                  />
                </div>
              )}
            </div>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  );
}
