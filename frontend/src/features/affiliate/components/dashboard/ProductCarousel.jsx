import Carousel from '../Carousel';
export default function ProductCarousel({ title, products, renderCard }) {
  return <Carousel label={title}>{products.map(renderCard)}</Carousel>;
}
