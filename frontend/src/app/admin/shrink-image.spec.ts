import { shrinkImage } from './shrink-image';

describe('shrinkImage', () => {
  const file = new File(['original'], 'shirt.png', { type: 'image/png' });
  const context = { fillRect: vi.fn(), drawImage: vi.fn() };
  let toBlob: (done: BlobCallback) => void;

  beforeEach(() => {
    toBlob = (done) => done(new Blob(['small'], { type: 'image/jpeg' }));
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(context as never);
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((done) => toBlob(done));
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  const photo = (width: number, height: number) =>
    vi.stubGlobal('createImageBitmap', async () => ({ width, height, close: vi.fn() }));

  it('shrinks a large photo and keeps its shape', async () => {
    photo(3200, 2400);
    const result = await shrinkImage(file);
    expect(result.type).toBe('image/jpeg');
    expect(await result.text()).toBe('small');
    expect(context.drawImage).toHaveBeenLastCalledWith(expect.anything(), 0, 0, 1600, 1200);
  });

  it('leaves small photos alone', async () => {
    photo(1600, 900);
    expect(await shrinkImage(file)).toBe(file);
  });

  it('sends the original when the browser cannot read or convert it', async () => {
    vi.stubGlobal('createImageBitmap', () => Promise.reject(new Error('unsupported')));
    expect(await shrinkImage(file)).toBe(file);
    photo(3200, 2400);
    toBlob = (done) => done(null);
    expect(await shrinkImage(file)).toBe(file);
  });
});
