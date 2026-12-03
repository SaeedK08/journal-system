import React, { useEffect, useRef, useState } from 'react';
import { uploadPatientImage, type ImageMetadata } from './api';

type Tool = 'draw' | 'text' | 'crop';

interface Point {
  x: number;
  y: number;
}

interface StrokeAnnotation {
  kind: 'stroke';
  color: string;
  width: number;
  points: Point[];
}

interface TextAnnotation {
  kind: 'text';
  color: string;
  fontSize: number;
  x: number;
  y: number;
  text: string;
}

type Annotation = StrokeAnnotation | TextAnnotation;

interface Rect {
  x: number;
  y: number;
  w: number;
  h: number;
}

interface EditorSnapshot {
  base: HTMLCanvasElement;
  annotations: Annotation[];
}

interface DraftText {
  x: number;
  y: number;
  text: string;
}

function createCanvasFromImage(img: HTMLImageElement): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = img.naturalWidth;
  c.height = img.naturalHeight;
  const ctx = c.getContext('2d');
  if (ctx) {
    ctx.drawImage(img, 0, 0);
  }
  return c;
}

function normalizeRect(start: Point, end: Point): Rect {
  const x = Math.min(start.x, end.x);
  const y = Math.min(start.y, end.y);
  return {
    x,
    y,
    w: Math.abs(end.x - start.x),
    h: Math.abs(end.y - start.y),
  };
}

function renderAnnotation(ctx: CanvasRenderingContext2D, ann: Annotation) {
  if (ann.kind === 'stroke') {
    if (ann.points.length === 0) return;
    ctx.save();
    ctx.strokeStyle = ann.color;
    ctx.fillStyle = ann.color;
    ctx.lineWidth = ann.width;
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    if (ann.points.length === 1) {
      ctx.beginPath();
      ctx.arc(ann.points[0].x, ann.points[0].y, ann.width / 2, 0, Math.PI * 2);
      ctx.fill();
    } else {
      ctx.beginPath();
      ctx.moveTo(ann.points[0].x, ann.points[0].y);
      for (let i = 1; i < ann.points.length; i++) {
        ctx.lineTo(ann.points[i].x, ann.points[i].y);
      }
      ctx.stroke();
    }
    ctx.restore();
  } else {
    ctx.save();
    ctx.font = `700 ${ann.fontSize}px system-ui, -apple-system, sans-serif`;
    ctx.textBaseline = 'top';
    const paddingX = Math.max(4, Math.round(ann.fontSize * 0.25));
    const paddingY = Math.max(2, Math.round(ann.fontSize * 0.15));
    const metrics = ctx.measureText(ann.text);
    const textHeight = ann.fontSize * 1.15;

    ctx.fillStyle = 'rgba(15, 23, 42, 0.55)';
    ctx.fillRect(
      ann.x - paddingX,
      ann.y - paddingY,
      metrics.width + paddingX * 2,
      textHeight + paddingY * 2,
    );

    ctx.fillStyle = ann.color;
    ctx.fillText(ann.text, ann.x, ann.y);
    ctx.restore();
  }
}

function drawScene(
  ctx: CanvasRenderingContext2D,
  base: HTMLCanvasElement,
  annotations: Annotation[],
) {
  ctx.clearRect(0, 0, base.width, base.height);
  ctx.drawImage(base, 0, 0);
  for (const ann of annotations) {
    renderAnnotation(ctx, ann);
  }
}

function buildEditedFileName(originalName: string): string {
  const base = originalName.replace(/\.[^.]+$/, '');
  const cleanBase = base.endsWith('-redigerad') ? base : `${base}-redigerad`;
  return `${cleanBase}.png`;
}

export function ImageEditorModal({
  image,
  blobUrl,
  patientFhirId,
  onSaved,
  onClose,
}: {
  image: ImageMetadata;
  blobUrl: string;
  patientFhirId: string;
  onSaved: (created: ImageMetadata) => void;
  onClose: () => void;
}) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const originalBaseRef = useRef<HTMLCanvasElement | null>(null);
  // Keep active stroke in a ref so pointermove draws imperatively at 60fps without React re-renders
  const liveStrokeRef = useRef<StrokeAnnotation | null>(null);
  const dragTextRef = useRef<{
    startClientX: number;
    startClientY: number;
    origX: number;
    origY: number;
  } | null>(null);

  const [baseCanvas, setBaseCanvas] = useState<HTMLCanvasElement | null>(null);
  const [annotations, setAnnotations] = useState<Annotation[]>([]);
  const [history, setHistory] = useState<EditorSnapshot[]>([]);

  const [tool, setTool] = useState<Tool>('draw');
  const [color, setColor] = useState('#ef4444');
  const [sizeLevel, setSizeLevel] = useState<'small' | 'medium' | 'large'>('medium');
  const [draftText, setDraftText] = useState<DraftText | null>(null);
  const [fileName, setFileName] = useState(() => buildEditedFileName(image.fileName));

  const [cropStart, setCropStart] = useState<Point | null>(null);
  const [cropRect, setCropRect] = useState<Rect | null>(null);

  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Load image into initial offscreen canvas
  useEffect(() => {
    const img = new Image();
    img.onload = () => {
      const initial = createCanvasFromImage(img);
      originalBaseRef.current = initial;
      setBaseCanvas(initial);
    };
    img.onerror = () => {
      setError('Kunde inte läsa in bilden i redigeraren.');
    };
    img.src = blobUrl;
  }, [blobUrl]);

  const getScaledStrokeWidth = (): number => {
    const minDim = baseCanvas ? Math.min(baseCanvas.width, baseCanvas.height) : 600;
    const scale = Math.max(1, minDim / 600);
    const basePx = sizeLevel === 'small' ? 3 : sizeLevel === 'medium' ? 6 : 12;
    return Math.round(basePx * scale);
  };

  const getScaledFontSize = (): number => {
    const minDim = baseCanvas ? Math.min(baseCanvas.width, baseCanvas.height) : 600;
    const scale = Math.max(1, minDim / 600);
    const basePx = sizeLevel === 'small' ? 18 : sizeLevel === 'medium' ? 28 : 42;
    return Math.round(basePx * scale);
  };

  // Re-render visible canvas only when committed scene or crop overlay changes
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || !baseCanvas) return;

    // Only reallocate canvas backing store when dimensions actually change!
    if (canvas.width !== baseCanvas.width || canvas.height !== baseCanvas.height) {
      canvas.width = baseCanvas.width;
      canvas.height = baseCanvas.height;
    }

    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    drawScene(ctx, baseCanvas, annotations);

    if (tool === 'crop' && cropRect && cropRect.w > 2 && cropRect.h > 2) {
      ctx.save();
      ctx.fillStyle = 'rgba(15, 23, 42, 0.5)';
      ctx.fillRect(0, 0, canvas.width, cropRect.y);
      ctx.fillRect(
        0,
        cropRect.y + cropRect.h,
        canvas.width,
        canvas.height - (cropRect.y + cropRect.h),
      );
      ctx.fillRect(0, cropRect.y, cropRect.x, cropRect.h);
      ctx.fillRect(
        cropRect.x + cropRect.w,
        cropRect.y,
        canvas.width - (cropRect.x + cropRect.w),
        cropRect.h,
      );

      const borderWidth = Math.max(2, Math.round(Math.min(canvas.width, canvas.height) / 250));
      ctx.strokeStyle = '#ffffff';
      ctx.lineWidth = borderWidth;
      ctx.setLineDash([borderWidth * 4, borderWidth * 3]);
      ctx.strokeRect(cropRect.x, cropRect.y, cropRect.w, cropRect.h);
      ctx.restore();
    }
  }, [baseCanvas, annotations, tool, cropRect]);

  const toCanvasPoint = (e: React.PointerEvent<HTMLCanvasElement>): Point | null => {
    const canvas = canvasRef.current;
    if (!canvas) return null;
    const rect = canvas.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return null;
    const x = ((e.clientX - rect.left) * canvas.width) / rect.width;
    const y = ((e.clientY - rect.top) * canvas.height) / rect.height;
    return {
      x: Math.max(0, Math.min(canvas.width, x)),
      y: Math.max(0, Math.min(canvas.height, y)),
    };
  };

  const pushHistory = () => {
    if (!baseCanvas) return;
    setHistory((prev) => [...prev, { base: baseCanvas, annotations }]);
  };

  const commitDraftText = (): Annotation[] => {
    if (!draftText) return annotations;
    const trimmed = draftText.text.trim();
    setDraftText(null);
    if (!trimmed) return annotations;

    pushHistory();
    const nextAnn: TextAnnotation = {
      kind: 'text',
      color,
      fontSize: getScaledFontSize(),
      x: draftText.x,
      y: draftText.y,
      text: trimmed,
    };
    const next = [...annotations, nextAnn];
    setAnnotations(next);
    return next;
  };

  const switchTool = (nextTool: Tool) => {
    if (draftText) {
      commitDraftText();
    }
    setTool(nextTool);
    setCropRect(null);
    setCropStart(null);
    setError(null);
  };

  const handlePointerDown = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!baseCanvas || saving) return;
    const pt = toCanvasPoint(e);
    if (!pt) return;
    setError(null);

    if (tool === 'draw') {
      e.currentTarget.setPointerCapture(e.pointerId);
      const stroke: StrokeAnnotation = {
        kind: 'stroke',
        color,
        width: getScaledStrokeWidth(),
        points: [pt],
      };
      liveStrokeRef.current = stroke;

      const ctx = canvasRef.current?.getContext('2d');
      if (ctx) {
        renderAnnotation(ctx, stroke);
      }
    } else if (tool === 'text') {
      if (draftText) {
        commitDraftText();
      }
      setDraftText({ x: pt.x, y: pt.y, text: '' });
    } else if (tool === 'crop') {
      e.currentTarget.setPointerCapture(e.pointerId);
      setCropStart(pt);
      setCropRect({ x: pt.x, y: pt.y, w: 0, h: 0 });
    }
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLCanvasElement>) => {
    if (!baseCanvas) return;
    const pt = toCanvasPoint(e);
    if (!pt) return;

    if (tool === 'draw' && liveStrokeRef.current) {
      const stroke = liveStrokeRef.current;
      const prevPt = stroke.points[stroke.points.length - 1];
      stroke.points.push(pt);

      // Draw only the incremental segment directly on the canvas (zero full redraw!)
      const ctx = canvasRef.current?.getContext('2d');
      if (ctx) {
        ctx.save();
        ctx.strokeStyle = stroke.color;
        ctx.lineWidth = stroke.width;
        ctx.lineCap = 'round';
        ctx.lineJoin = 'round';
        ctx.beginPath();
        ctx.moveTo(prevPt.x, prevPt.y);
        ctx.lineTo(pt.x, pt.y);
        ctx.stroke();
        ctx.restore();
      }
    } else if (tool === 'crop' && cropStart) {
      setCropRect(normalizeRect(cropStart, pt));
    }
  };

  const handlePointerUp = () => {
    if (tool === 'draw' && liveStrokeRef.current) {
      const finished = liveStrokeRef.current;
      liveStrokeRef.current = null;
      pushHistory();
      setAnnotations((prev) => [...prev, finished]);
    } else if (tool === 'crop' && cropStart) {
      setCropStart(null);
    }
  };

  // Dragging the floating text box smoothly over the image
  const handleTextDragStart = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!draftText) return;
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
    dragTextRef.current = {
      startClientX: e.clientX,
      startClientY: e.clientY,
      origX: draftText.x,
      origY: draftText.y,
    };
  };

  const handleTextDragMove = (e: React.PointerEvent<HTMLDivElement>) => {
    const drag = dragTextRef.current;
    const canvas = canvasRef.current;
    if (!drag || !canvas) return;
    const rect = canvas.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;

    const dx = ((e.clientX - drag.startClientX) * canvas.width) / rect.width;
    const dy = ((e.clientY - drag.startClientY) * canvas.height) / rect.height;

    setDraftText((prev) =>
      prev
        ? {
            ...prev,
            x: Math.max(0, Math.min(canvas.width - 10, drag.origX + dx)),
            y: Math.max(0, Math.min(canvas.height - 10, drag.origY + dy)),
          }
        : null,
    );
  };

  const handleTextDragEnd = () => {
    dragTextRef.current = null;
  };

  const handleApplyCrop = () => {
    if (!baseCanvas || !cropRect) return;
    const sx = Math.round(cropRect.x);
    const sy = Math.round(cropRect.y);
    const sw = Math.round(cropRect.w);
    const sh = Math.round(cropRect.h);

    if (sw < 10 || sh < 10) {
      setError('Markera ett större område för att beskära.');
      return;
    }

    const baked = document.createElement('canvas');
    baked.width = baseCanvas.width;
    baked.height = baseCanvas.height;
    const bakedCtx = baked.getContext('2d');
    if (!bakedCtx) return;
    drawScene(bakedCtx, baseCanvas, annotations);

    const cropped = document.createElement('canvas');
    cropped.width = sw;
    cropped.height = sh;
    const croppedCtx = cropped.getContext('2d');
    if (!croppedCtx) return;
    croppedCtx.drawImage(baked, sx, sy, sw, sh, 0, 0, sw, sh);

    pushHistory();
    setBaseCanvas(cropped);
    setAnnotations([]);
    setCropRect(null);
    setCropStart(null);
    setTool('draw');
    setError(null);
  };

  const handleUndo = () => {
    if (draftText) {
      setDraftText(null);
      return;
    }
    if (history.length === 0) return;
    const previous = history[history.length - 1];
    setHistory((prev) => prev.slice(0, -1));
    setBaseCanvas(previous.base);
    setAnnotations(previous.annotations);
    setCropRect(null);
    setCropStart(null);
    setError(null);
  };

  const handleReset = () => {
    if (!originalBaseRef.current) return;
    setBaseCanvas(originalBaseRef.current);
    setAnnotations([]);
    setHistory([]);
    setDraftText(null);
    setCropRect(null);
    setCropStart(null);
    setError(null);
  };

  const handleSave = async () => {
    if (!baseCanvas) return;
    const trimmedName = fileName.trim();
    if (!trimmedName) {
      setError('Filnamn får inte vara tomt.');
      return;
    }

    // Commit any active draft text so typed text is never lost on save
    const finalAnnotations = draftText ? commitDraftText() : annotations;

    setSaving(true);
    setError(null);

    try {
      const exportCanvas = document.createElement('canvas');
      exportCanvas.width = baseCanvas.width;
      exportCanvas.height = baseCanvas.height;
      const exportCtx = exportCanvas.getContext('2d');
      if (!exportCtx) {
        throw new Error('Kunde inte exportera bilden.');
      }
      drawScene(exportCtx, baseCanvas, finalAnnotations);

      const blob = await new Promise<Blob | null>((resolve) =>
        exportCanvas.toBlob(resolve, 'image/png'),
      );
      if (!blob) {
        throw new Error('Kunde inte skapa PNG-fil.');
      }

      const finalName = trimmedName.toLowerCase().endsWith('.png')
        ? trimmedName
        : `${trimmedName}.png`;
      const editedFile = new File([blob], finalName, { type: 'image/png' });
      const rootOriginalId = image.originalImageId ?? image.id;

      const created = await uploadPatientImage(patientFhirId, editedFile, rootOriginalId);
      onSaved(created);
      onClose();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Kunde inte spara redigerad kopia.');
    } finally {
      setSaving(false);
    }
  };

  const hasValidCrop = cropRect !== null && cropRect.w >= 10 && cropRect.h >= 10;

  return (
    <div className="image-lightbox" onClick={() => !saving && onClose()}>
      <div
        className="image-lightbox-content image-editor-modal"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="image-lightbox-header">
          <div>
            <strong>✏️ Redigera bild</strong>
            <span style={{ marginLeft: 8, fontSize: 12, color: '#64748b' }}>
              Originalet bevaras oförändrat
            </span>
          </div>
          <button type="button" className="btn-back" onClick={onClose} disabled={saving}>
            Stäng
          </button>
        </div>

        {/* Toolbar */}
        <div className="editor-toolbar">
          <div className="editor-tool-group">
            <button
              type="button"
              className={`btn-back ${tool === 'draw' ? 'editor-btn-active' : ''}`}
              onClick={() => switchTool('draw')}
            >
              ✏️ Rita
            </button>
            <button
              type="button"
              className={`btn-back ${tool === 'text' ? 'editor-btn-active' : ''}`}
              onClick={() => switchTool('text')}
            >
              🔤 Text
            </button>
            <button
              type="button"
              className={`btn-back ${tool === 'crop' ? 'editor-btn-active' : ''}`}
              onClick={() => switchTool('crop')}
            >
              ✂️ Beskär
            </button>
          </div>

          {tool !== 'crop' && (
            <div className="editor-tool-group">
              <label className="editor-inline-label">
                Färg
                <input
                  type="color"
                  value={color}
                  onChange={(e) => setColor(e.target.value)}
                  className="editor-color-input"
                />
              </label>
              <select
                value={sizeLevel}
                onChange={(e) => setSizeLevel(e.target.value as 'small' | 'medium' | 'large')}
                className="form-control editor-select"
              >
                <option value="small">Liten</option>
                <option value="medium">Medel</option>
                <option value="large">Stor</option>
              </select>
            </div>
          )}

          <div className="editor-tool-group" style={{ marginLeft: 'auto' }}>
            <button
              type="button"
              className="btn-back"
              onClick={handleUndo}
              disabled={(history.length === 0 && !draftText) || saving}
            >
              ↩️ Ångra
            </button>
            <button
              type="button"
              className="btn-back"
              onClick={handleReset}
              disabled={(history.length === 0 && !cropRect && !draftText) || saving}
            >
              🗑️ Rensa
            </button>
          </div>
        </div>

        {/* Context hint for Text or Crop */}
        {tool === 'text' && (
          <div className="editor-subbar">
            <span style={{ fontSize: 13, color: '#475569' }}>
              Klicka var som helst på bilden för att skapa en textruta. Dra i handtaget för att
              flytta den och tryck <strong>Enter</strong> (eller <strong>✓</strong>) för att fästa.
            </span>
          </div>
        )}

        {tool === 'crop' && (
          <div className="editor-subbar">
            <span style={{ fontSize: 13, color: '#475569', flex: 1 }}>
              Dra med musen över området du vill behålla.
            </span>
            <button
              type="button"
              className="btn-action"
              onClick={handleApplyCrop}
              disabled={!hasValidCrop || saving}
            >
              Tillämpa beskärning
            </button>
          </div>
        )}

        {error && (
          <div className="error-banner" style={{ margin: 0 }}>
            ⚠️ {error}
          </div>
        )}

        {/* Canvas workspace + floating draggable text overlay */}
        <div className="editor-canvas-wrap">
          {!baseCanvas ? (
            <div style={{ color: '#cbd5e1', padding: 40, fontSize: 14 }}>Laddar bild...</div>
          ) : (
            <div className="editor-canvas-stage">
              <canvas
                ref={canvasRef}
                className="editor-canvas"
                style={{ cursor: tool === 'text' ? 'text' : 'crosshair' }}
                onPointerDown={handlePointerDown}
                onPointerMove={handlePointerMove}
                onPointerUp={handlePointerUp}
                onPointerCancel={handlePointerUp}
              />

              {draftText && (
                <div
                  className="editor-floating-text"
                  style={{
                    left: `${(draftText.x / baseCanvas.width) * 100}%`,
                    top: `${(draftText.y / baseCanvas.height) * 100}%`,
                  }}
                  onClick={(e) => e.stopPropagation()}
                >
                  <div className="editor-floating-text-bar">
                    <span
                      className="editor-drag-handle"
                      onPointerDown={handleTextDragStart}
                      onPointerMove={handleTextDragMove}
                      onPointerUp={handleTextDragEnd}
                      onPointerCancel={handleTextDragEnd}
                      title="Dra för att flytta"
                    >
                      ⠿ Flytta
                    </span>
                    <button
                      type="button"
                      className="editor-mini-btn confirm"
                      onClick={(e) => {
                        e.stopPropagation();
                        commitDraftText();
                      }}
                      title="Fäst text"
                    >
                      ✓
                    </button>
                    <button
                      type="button"
                      className="editor-mini-btn cancel"
                      onClick={(e) => {
                        e.stopPropagation();
                        setDraftText(null);
                      }}
                      title="Avbryt"
                    >
                      ×
                    </button>
                  </div>
                  <input
                    type="text"
                    autoFocus
                    className="editor-floating-input"
                    style={{
                      color,
                      fontSize: sizeLevel === 'small' ? 14 : sizeLevel === 'medium' ? 18 : 24,
                    }}
                    placeholder="Skriv text..."
                    value={draftText.text}
                    onChange={(e) =>
                      setDraftText((prev) => (prev ? { ...prev, text: e.target.value } : null))
                    }
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault();
                        commitDraftText();
                      } else if (e.key === 'Escape') {
                        e.preventDefault();
                        setDraftText(null);
                      }
                    }}
                  />
                </div>
              )}
            </div>
          )}
        </div>

        {/* Footer: filename + save */}
        <div className="editor-footer">
          <input
            type="text"
            className="form-control"
            value={fileName}
            onChange={(e) => setFileName(e.target.value)}
            placeholder="Filnamn för ny kopia..."
            style={{ flex: 1 }}
            disabled={saving}
          />
          <button type="button" className="btn-back" onClick={onClose} disabled={saving}>
            Avbryt
          </button>
          <button
            type="button"
            className="btn-action"
            onClick={handleSave}
            disabled={!baseCanvas || saving}
            style={{ whiteSpace: 'nowrap' }}
          >
            {saving ? 'Sparar kopia...' : '💾 Spara ny kopia'}
          </button>
        </div>
      </div>
    </div>
  );
}
