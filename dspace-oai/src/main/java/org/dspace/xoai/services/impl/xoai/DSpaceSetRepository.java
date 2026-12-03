/**
 * The contents of this file are subject to the license and copyright
 * detailed in the LICENSE and NOTICE files at the root of the source
 * tree and available online at
 *
 * http://www.dspace.org/license/
 */
package org.dspace.xoai.services.impl.xoai;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

import com.lyncode.xoai.dataprovider.core.ListSetsResult;
import com.lyncode.xoai.dataprovider.core.Set;
import com.lyncode.xoai.dataprovider.services.api.SetRepository;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.dspace.content.Collection;
import org.dspace.content.Community;
import org.dspace.content.DSpaceObject;
import org.dspace.content.MetadataField;
import org.dspace.content.MetadataSchemaEnum;
import org.dspace.content.MetadataValue;
import org.dspace.content.factory.ContentServiceFactory;
import org.dspace.content.service.CollectionService;
import org.dspace.content.service.CommunityService;
import org.dspace.content.service.MetadataFieldService;
import org.dspace.content.service.MetadataValueService;
import org.dspace.core.Context;
import org.dspace.handle.factory.HandleServiceFactory;
import org.dspace.handle.service.HandleService;
import org.dspace.xoai.data.DSpaceSet;
import org.dspace.xoai.util.DdcUtils;

/**
 * @author Lyncode Development Team (dspace at lyncode dot com)
 */
public class DSpaceSetRepository implements SetRepository {
    private static final Logger log = LogManager.getLogger(DSpaceSetRepository.class);

    private final Context _context;

    private final HandleService handleService;
    private final CommunityService communityService;
    private final CollectionService collectionService;
    private final MetadataFieldService metadataFieldService;
    private final MetadataValueService metadataValueService;

    public DSpaceSetRepository(Context context) {
        _context = context;
        handleService = HandleServiceFactory.getInstance().getHandleService();
        communityService = ContentServiceFactory.getInstance().getCommunityService();
        collectionService = ContentServiceFactory.getInstance().getCollectionService();
        metadataFieldService = ContentServiceFactory.getInstance().getMetadataFieldService();
        metadataValueService = ContentServiceFactory.getInstance().getMetadataValueService();
    }

    /**
     * Produce a list of DSpaceCommunitySet.  The list is the full
     * list of Communities ordered alphabetically by name.
     *
     * @return the Community list with communities converted into DSpaceSets.
     */
    private List<Set> communities() {
        List<Set> communities = new ArrayList<>();
        try {
            List<Community> communityList = communityService.findAll(_context);
            for (Community community : communityList) {
                communities.add(DSpaceSet.newDSpaceCommunitySet(
                    community.getHandle(),
                    community.getName()));
            }
        } catch (SQLException e) {
            log.error(e.getMessage(), e);
        }
        return communities;
    }

    /**
     * Produce a list of DSpaceCollectionSet.  The list is the full
     * list of Collections ordered alphabetically by name.
     *
     * @return the Collection list with collections converted into DSpaceSets
     */
    private List<Set> collections() {
        List<Set> collections = new ArrayList<>();
        try {
            List<Collection> collectionList = collectionService.findAll(_context);
            for (Collection collection : collectionList) {
                collections.add(DSpaceSet.newDSpaceCollectionSet(
                    collection.getHandle(),
                    collection.getName()));
            }
        } catch (SQLException e) {
            log.error(e.getMessage(), e);
        }
        return collections;
    }

    private List<DSpaceSet> ddcs() {
        HashSet<DSpaceSet> ddcSet = new HashSet<>();

        try {
            MetadataField ddcMetadataField = metadataFieldService.findByElement(
                _context,
                MetadataSchemaEnum.DC.getName(),
                "subject",
                "ddc");
            List<MetadataValue> ddcs = metadataValueService.findByField(_context, ddcMetadataField);
            for (MetadataValue ddcValue : ddcs) {
                var ddcNumbers = DdcUtils.extractDdcNumbers(ddcValue.getValue());
                for (String ddcNumber : ddcNumbers) {
                    log.debug("DDC added to array: " + ddcNumber);
                    ddcSet.add(DSpaceSet.newDSpaceDDCSet(ddcNumber));
                }
            }
        } catch (SQLException | IOException e) {
            log.error(e.getMessage(), e);
        }
        return ddcSet.stream().toList();
    }

    @Override
    public ListSetsResult retrieveSets(int offset, int pageSize) {
        // database sets
        log.debug("Querying sets. Offset: " + offset + " - Page size: " + pageSize);

        var communities = communities();
        var collections = collections();
        var ddcs = ddcs();

        int communityCount = communities.size();
        log.debug("Communities: " + communityCount);
        int collectionCount = collections.size();
        log.debug("Collections: " + collectionCount);
        int ddcCount = ddcs.size();
        log.debug("DDC Count: " + ddcCount);

        List<Set> combined = Stream.concat(
            communities.stream(), Stream.concat(collections.stream(), ddcs.stream())).toList();
        int totalCount = combined.size();
        log.debug("Total count: " + totalCount);

        List<Set> page;
        if (offset < 0 || offset > totalCount) {
            page = List.of();
        } else if (offset + pageSize > totalCount) {
            page = combined.subList(offset, totalCount);
        } else {
            page = combined.subList(offset, offset + pageSize);
        }

        var hasMoreResults = offset + pageSize < totalCount;
        log.debug("Has More Results: " + ((hasMoreResults) ? "Yes" : "No"));
        return new ListSetsResult(hasMoreResults, page, totalCount);
    }

    @Override
    public boolean supportSets() {
        return true;
    }

    @Override
    public boolean exists(String setSpec) {
        if (setSpec.startsWith("col_")) {
            try {

                DSpaceObject dso = handleService.resolveToObject(_context,
                                                                 setSpec.replace("col_", "").replace("_", "/"));
                if (dso == null || !(dso instanceof Collection)) {
                    return false;
                }
                return true;
            } catch (SQLException ex) {
                log.error(ex.getMessage(), ex);
            }
        } else if (setSpec.startsWith("com_")) {
            try {
                DSpaceObject dso = handleService.resolveToObject(_context,
                                                                 setSpec.replace("com_", "").replace("_", "/"));
                if (dso == null || !(dso instanceof Community)) {
                    return false;
                }
                return true;
            } catch (SQLException ex) {
                log.error(ex.getMessage(), ex);
            }
        } else if (setSpec.startsWith("ddc:")) {
            var givenSet = DSpaceSet.newDSpaceDDCSet(setSpec.replace("ddc:", ""));
            var ddcs = ddcs();
            return ddcs.stream().anyMatch(ddcSet -> ddcSet.equals(givenSet));
        }
        return false;
    }

}

