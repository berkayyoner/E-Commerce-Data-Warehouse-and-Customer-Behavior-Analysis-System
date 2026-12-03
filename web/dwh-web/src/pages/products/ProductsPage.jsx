import PageTitle from '../../components/layout/PageTitle'
import useT from '../../hooks/useT'
import CatalogView from './CatalogView'

/** Products: the catalog from the database, with create, edit and delete for administrators. */
export default function ProductsPage() {
  const { t } = useT()

  return (
    <div className="page">
      <PageTitle title={t('products.title')} subtitle={t('products.subtitle')} />
      <CatalogView />
    </div>
  )
}
