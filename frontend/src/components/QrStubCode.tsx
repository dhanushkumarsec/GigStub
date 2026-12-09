import { useEffect, useState } from 'react';
import QRCode from 'qrcode';

interface QrStubCodeProps {
  value: string;
  size?: number;
}

export function QrStubCode({ value, size = 104 }: QrStubCodeProps) {
  const [svgMarkup, setSvgMarkup] = useState<string>('');

  useEffect(() => {
    let active = true;
    QRCode.toString(value, {
      type: 'svg',
      margin: 1,
      width: size,
      color: {
        dark: '#141414',
        light: '#F2EBDD',
      },
    })
      .then((svg) => {
        if (active) setSvgMarkup(svg);
      })
      .catch(() => {
        if (active) setSvgMarkup('');
      });
    return () => {
      active = false;
    };
  }, [value, size]);

  if (!svgMarkup) {
    return (
      <div
        style={{
          width: size,
          height: size,
          border: '2px solid #141414',
          display: 'grid',
          placeItems: 'center',
          fontFamily: 'var(--font-mono)',
          fontSize: '10px',
        }}
      >
        QR
      </div>
    );
  }

  return (
    <div
      style={{
        width: size,
        height: size,
        border: '2px solid #141414',
        background: '#F2EBDD',
        lineHeight: 0,
      }}
      aria-label={`Ticket QR ${value}`}
      dangerouslySetInnerHTML={{ __html: svgMarkup }}
    />
  );
}
