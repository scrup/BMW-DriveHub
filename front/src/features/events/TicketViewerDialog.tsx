import { useEffect, useState } from 'react';
import { CheckCircle2, Copy, Download, QrCode, Ticket as TicketIcon } from 'lucide-react';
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
import { eventService } from '@/src/services/eventService';
import type { EventTicket } from '@/src/types/event';
import { extractApiErrorMessage } from '@/src/utils/apiError';
import { formatDateTime } from '@/src/utils/formatters';

interface TicketViewerDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  ticket: EventTicket | null;
  eventTitle?: string;
  userId: string;
}

export function TicketViewerDialog({
  open,
  onOpenChange,
  ticket,
  eventTitle,
  userId,
}: TicketViewerDialogProps) {
  const [qrUrl, setQrUrl] = useState<string | null>(null);
  const [qrLoading, setQrLoading] = useState(false);
  const [qrError, setQrError] = useState<string | null>(null);
  const [downloadingPdf, setDownloadingPdf] = useState(false);

  useEffect(() => {
    if (!open || !ticket || !userId) {
      return;
    }
    let objectUrl: string | null = null;
    let active = true;

    setQrLoading(true);
    setQrError(null);
    eventService
      .fetchTicketQrBlob(ticket.id, userId)
      .then((blob) => {
        if (!active) return;
        objectUrl = URL.createObjectURL(blob);
        setQrUrl(objectUrl);
      })
      .catch((err) => {
        if (!active) return;
        setQrError(extractApiErrorMessage(err));
      })
      .finally(() => {
        if (active) setQrLoading(false);
      });

    return () => {
      active = false;
      if (objectUrl) {
        URL.revokeObjectURL(objectUrl);
      }
      setQrUrl(null);
    };
  }, [open, ticket, userId]);

  const handleDownloadPdf = async () => {
    if (!ticket) return;
    setDownloadingPdf(true);
    try {
      const pdfBlob = await eventService.downloadTicketPdf(ticket.id, userId);
      const url = URL.createObjectURL(pdfBlob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = `bmw-ticket-${ticket.ticketCode}.pdf`;
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      URL.revokeObjectURL(url);
      toast.success('Ticket PDF downloaded.');
    } catch (err) {
      toast.error(extractApiErrorMessage(err));
    } finally {
      setDownloadingPdf(false);
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-md">
        <DialogHeader>
          <div className="flex items-center justify-between gap-2 pr-6">
            <span className="inline-flex items-center gap-1.5 text-xs font-medium text-[#1C69D4]">
              <TicketIcon className="h-3.5 w-3.5" aria-hidden="true" />
              <span>Official E-Ticket</span>
            </span>
            {ticket ? (
              <Badge variant={ticket.used ? 'neutral' : 'success'}>
                {ticket.used ? 'USED' : 'VALID'}
              </Badge>
            ) : null}
          </div>
          <DialogTitle>{eventTitle ?? 'BMW Event Ticket'}</DialogTitle>
          <DialogDescription>
            Present this QR code to the BMW DriveHub check-in scanner during the event.
          </DialogDescription>
        </DialogHeader>

        {ticket ? (
          <div className="space-y-4">
            <div className="overflow-hidden rounded-xl border border-border bg-white shadow-sm">
              <div className="flex h-1.5 w-full">
                <div className="h-full w-3/5 bg-[#1C69D4]" />
                <div className="h-full w-1/4 bg-[#002D72]" />
                <div className="h-full w-[15%] bg-[#DC2626]" />
              </div>
              <div className="flex flex-col items-center justify-center p-4">
                {qrLoading ? (
                  <div className="flex h-52 w-52 items-center justify-center text-xs text-slate-500">
                    Loading QR code...
                  </div>
                ) : qrError ? (
                  <div className="flex h-52 w-52 flex-col items-center justify-center text-center text-xs text-red-500">
                    <QrCode className="mb-2 h-8 w-8 opacity-60" />
                    <span>{qrError}</span>
                  </div>
                ) : qrUrl ? (
                  <img
                    src={qrUrl}
                    alt="BMW DriveHub ticket QR code"
                    width={264}
                    height={264}
                    className="aspect-square h-auto w-full max-w-[264px] bg-white object-contain"
                  />
                ) : null}
                <p className="mt-2 text-[11px] font-medium uppercase tracking-wider text-slate-500">
                  Single-use ticket · Staff scanner
                </p>
              </div>
            </div>

            <div className="space-y-2 rounded-lg border border-border bg-secondary/40 p-3 text-xs">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-muted-foreground">Ticket Code</span>
                <span className="min-w-0 break-all font-mono font-semibold text-foreground">
                  {ticket.ticketCode}
                </span>
              </div>
              <div className="flex items-center justify-between gap-2">
                <span className="text-muted-foreground">Issued At</span>
                <span className="font-mono text-foreground tabular-nums">
                  {formatDateTime(ticket.issuedAt)}
                </span>
              </div>
              {ticket.used && ticket.checkInDate ? (
                <div className="flex items-center justify-between gap-2 text-emerald-500">
                  <span className="inline-flex items-center gap-1">
                    <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>Checked In</span>
                  </span>
                  <span className="font-mono tabular-nums">
                    {formatDateTime(ticket.checkInDate)}
                  </span>
                </div>
              ) : null}
            </div>

            <div className="grid gap-2 sm:grid-cols-2">
              <Button asChild variant="outline" className="w-full" disabled={!qrUrl}>
                {qrUrl ? (
                  <a href={qrUrl} download={`bmw-ticket-${ticket.id}.png`}>
                    <QrCode className="size-4" aria-hidden="true" /> Download QR image
                  </a>
                ) : <span><QrCode className="size-4" aria-hidden="true" /> Download QR image</span>}
              </Button>
              <Button type="button" variant="outline" className="w-full" onClick={async () => {
                try {
                  await navigator.clipboard.writeText(ticket.ticketCode);
                  toast.success('Ticket code copied.');
                } catch {
                  toast.info('Select and copy the ticket code manually.');
                }
              }}>
                <Copy className="size-4" aria-hidden="true" /> Copy ticket code
              </Button>
            </div>
            <Button
              type="button"
              className="w-full"
              disabled={downloadingPdf}
              onClick={() => void handleDownloadPdf()}
            >
              <Download className="h-4 w-4" aria-hidden="true" />
              <span>{downloadingPdf ? 'Generating PDF...' : 'Download printable A4 ticket'}</span>
            </Button>
          </div>
        ) : null}
      </DialogContent>
    </Dialog>
  );
}
